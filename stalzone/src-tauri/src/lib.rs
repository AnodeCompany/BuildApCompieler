use std::time::Duration;

#[tauri::command]
async fn api(client: tauri::State<'_, reqwest::Client>, id: String, secret: String, region: String, kind: String, item: String) -> Result<String, String> {
    if !["ru", "eu", "na", "sea", "nea"].contains(&region.as_str())
        || !["lots", "history"].contains(&kind.as_str())
        || !item.chars().all(|c| c.is_ascii_alphanumeric())
    {
        return Err("Неверный запрос".into());
    }
    let sort = if kind == "lots" { "&sort=buyout_price&order=asc" } else { "" };
    let url = format!("https://eapi.stalzone.com/{region}/auction/{item}/{kind}?additional=true&limit=100{sort}");
    let net = |_| "Нет ответа от сервера: проверьте интернет и VPN".to_string();
    let r = client.get(url).header("Client-Id", id).header("Client-Secret", secret).send().await.map_err(net)?;
    if !r.status().is_success() {
        return Err(format!("Ошибка {}", r.status().as_u16()));
    }
    r.text().await.map_err(net)
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let client = reqwest::Client::builder().timeout(Duration::from_secs(45)).build().expect("http client");
    tauri::Builder::default()
        .manage(client)
        .invoke_handler(tauri::generate_handler![api])
        .run(tauri::generate_context!())
        .expect("error while running app");
}
