use std::time::Duration;

#[tauri::command]
async fn api(client: tauri::State<'_, reqwest::Client>, url: String, id: String, secret: String) -> Result<String, String> {
    if !url.starts_with("https://eapi.stalzone.com/") {
        return Err("Недопустимый адрес".into());
    }
    let r = client.get(url).header("Client-Id", id).header("Client-Secret", secret)
        .send().await.map_err(|e| format!("Нет связи с API: {e}"))?;
    if !r.status().is_success() {
        return Err(format!("Ошибка {}", r.status().as_u16()));
    }
    r.text().await.map_err(|e| e.to_string())
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let client = reqwest::Client::builder().timeout(Duration::from_secs(45)).build().expect("http client");
    tauri::Builder::default()
        .manage(client)
        .invoke_handler(tauri::generate_handler![api])
        .run(tauri::generate_context!())
        .expect("run");
}
