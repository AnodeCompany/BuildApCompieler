"""Быстрая CPU-текстура для меша Hunyuan3D: проекция входной картинки на вершины.

Настоящий Hunyuan3D-Paint требует CUDA, на CPU-раннере GitHub Actions не запускается.
Здесь: 1) подбираем из 24 поворотов куба тот, при котором силуэт меша лучше всего совпадает
с силуэтом картинки (так не зависим от ориентации осей модели); 2) красим видимые вершины
цветом из картинки (z-буфер + нормали); 3) скрытые вершины берут цвет у ближайших видимых
и слегка сглаживаются по соседям меша. Результат — цвета вершин (COLOR_0 в .glb).
"""
import itertools
import numpy as np
from scipy import ndimage
from scipy.sparse import coo_matrix
from scipy.spatial import cKDTree

G = 256  # сетка для сравнения силуэтов


def _rotations():
    out = []
    for perm in itertools.permutations(range(3)):
        for signs in itertools.product((1, -1), repeat=3):
            m = np.zeros((3, 3))
            for i, (p, s) in enumerate(zip(perm, signs)):
                m[i, p] = s
            if np.linalg.det(m) > 0:
                out.append(m)
    return out


def _fit(w, h):
    return (G - 12) / max(w, h, 1e-9)


def _mesh_silhouette(uv):
    mn, mx = uv.min(0), uv.max(0)
    s = _fit(*(mx - mn))
    c = (uv - (mn + mx) / 2) * s + G / 2
    ix = np.clip(c[:, 0].astype(int), 0, G - 1)
    iy = np.clip((G - 1 - c[:, 1]).astype(int), 0, G - 1)
    m = np.zeros((G, G), bool)
    m[iy, ix] = True
    m = ndimage.binary_dilation(m, iterations=2)
    m = ndimage.binary_erosion(m, iterations=1)
    return ndimage.binary_fill_holes(m)


def _image_silhouette(alpha):
    ys, xs = np.nonzero(alpha)
    y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
    crop = alpha[y0:y1, x0:x1]
    s = _fit(x1 - x0, y1 - y0)
    h, w = max(1, int(round((y1 - y0) * s))), max(1, int(round((x1 - x0) * s)))
    r = ndimage.zoom(crop.astype(float), (h / crop.shape[0], w / crop.shape[1]), order=1) > 0.5
    out = np.zeros((G, G), bool)
    oy, ox = (G - r.shape[0]) // 2, (G - r.shape[1]) // 2
    out[oy:oy + r.shape[0], ox:ox + r.shape[1]] = r[:G, :G]
    return out


def best_rotation(verts, alpha):
    """Поворот куба, при котором вид спереди (камера на +Z) лучше всего совпадает с силуэтом картинки."""
    rng = np.random.default_rng(0)
    pts = verts if len(verts) <= 60000 else verts[rng.choice(len(verts), 60000, replace=False)]
    target = _image_silhouette(alpha)
    best, best_iou = None, -1.0
    for m in _rotations():
        sil = _mesh_silhouette((pts @ m.T)[:, :2])
        inter = np.logical_and(sil, target).sum()
        union = np.logical_or(sil, target).sum()
        iou = inter / union if union else 0
        if iou > best_iou:
            best, best_iou = m, iou
    return best, best_iou


def project_colors(mesh, rgba, progress=None):
    """rgba: PIL.Image RGBA (после удаления фона). Возвращает (N,4) uint8 цвета вершин и IoU."""
    img = np.asarray(rgba.convert('RGBA'))
    alpha = img[..., 3] > 127
    if alpha.sum() < 50:
        alpha = np.ones(alpha.shape, bool)
    verts = np.asarray(mesh.vertices, dtype=np.float64)
    normals = np.asarray(mesh.vertex_normals, dtype=np.float64)
    if progress: progress('rotation')
    m, iou = best_rotation(verts, alpha)
    v = verts @ m.T
    n = normals @ m.T

    ys, xs = np.nonzero(alpha)
    x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    mn, mx = v[:, :2].min(0), v[:, :2].max(0)
    s = min((x1 - x0) / max(mx[0] - mn[0], 1e-9), (y1 - y0) / max(mx[1] - mn[1], 1e-9))
    cu, cv = (mn + mx) / 2
    px = (x0 + x1) / 2 + (v[:, 0] - cu) * s
    py = (y0 + y1) / 2 - (v[:, 1] - cv) * s
    H, W = img.shape[:2]
    pxc, pyc = np.clip(px, 0, W - 1), np.clip(py, 0, H - 1)

    # z-буфер: прячем вершины, закрытые другими
    cell = max(1.0, max(W, H) / 384)
    gx, gy = (pxc / cell).astype(int), (pyc / cell).astype(int)
    gw = int(W / cell) + 2
    key = gy * gw + gx
    zb = np.full(key.max() + 1, -np.inf)
    np.maximum.at(zb, key, v[:, 2])
    depth_eps = 0.03 * (v[:, 2].max() - v[:, 2].min() + 1e-9)
    visible = (v[:, 2] >= zb[key] - depth_eps) & (n[:, 2] > 0.2)
    if visible.sum() < 10:
        visible = n[:, 2] > -1  # на всякий случай: красим всё проекцией

    # билинейная выборка цвета
    x_0, y_0 = np.floor(pxc).astype(int), np.floor(pyc).astype(int)
    x_1, y_1 = np.minimum(x_0 + 1, W - 1), np.minimum(y_0 + 1, H - 1)
    fx, fy = (pxc - x_0)[:, None], (pyc - y_0)[:, None]
    rgb = img[..., :3].astype(np.float64)
    col = (rgb[y_0, x_0] * (1 - fx) * (1 - fy) + rgb[y_0, x_1] * fx * (1 - fy)
           + rgb[y_1, x_0] * (1 - fx) * fy + rgb[y_1, x_1] * fx * fy)

    hidden = ~visible
    if hidden.any() and visible.any():
        if progress: progress('fill')
        tree = cKDTree(verts[visible])
        k = min(6, int(visible.sum()))
        d, idx = tree.query(verts[hidden], k=k)
        d = d.reshape(-1, k) + 1e-9
        wgt = 1.0 / d
        wgt /= wgt.sum(1, keepdims=True)
        src = col[visible][idx.reshape(-1, k)]
        col[hidden] = (src * wgt[..., None]).sum(1)
        # сглаживание скрытой части по рёбрам меша
        e = np.asarray(mesh.edges_unique)
        nv = len(verts)
        a = coo_matrix((np.ones(len(e)), (e[:, 0], e[:, 1])), shape=(nv, nv))
        a = (a + a.T).tocsr()
        deg = np.asarray(a.sum(1)).ravel()
        deg[deg == 0] = 1
        for _ in range(6):
            avg = (a @ col) / deg[:, None]
            col[hidden] = 0.5 * col[hidden] + 0.5 * avg[hidden]
    out = np.concatenate([np.clip(col, 0, 255), np.full((len(col), 1), 255.0)], 1).astype(np.uint8)
    return out, float(iou)


def apply_texture(mesh, rgba, progress=None):
    import trimesh
    colors, iou = project_colors(mesh, rgba, progress)
    mesh = mesh.copy()
    mesh.visual = trimesh.visual.ColorVisuals(mesh, vertex_colors=colors)
    return mesh, iou
