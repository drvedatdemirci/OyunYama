# OyunYama

Android için geliştirilmiş oyun dil dosyası çeviri ve yama aracı (Kotlin / Material 3).

## Özellikler
- **Desteklenen Formatlar:** `.json`, `.srt`, `.csv`, `.xml`, `.po` / `.pot`, `.ini` / `.properties` / `.cfg` / `.lang`, `.rpy` (Ren'Py), `.txt`
- **Değişken ve Etiket Koruma:** `%s`, `%1$d`, `{player}`, `{{var}}`, `<color=...>`, `[E]`, `\n`, RPG Maker kodları (`\N[1]`, `\C[2]`)
- **Çeviri Motorları:**
  - Ücretsiz (API anahtarsız): Google Translate (GTX), MyMemory
  - API anahtarlı: Google Gemini API, OpenAI uyumlu API (OpenRouter, DeepSeek, Ollama), DeepL API
- **Özel Oyun Terim Sözlüğü (Glossary)**
- **PS5 / Konsol Uyarlama Aracı:**
  - DualSense tuş/sembol uyarlaması (`✕`, `□`, `△`, `○`, `L1/R1`, `L2/R2`, `L3`, `Options`, `Touchpad`)
  - PC'ye özel ifade tespiti ve raporu (`Masaüstüne çık`, `Alt+F4`, `DLSS`, `V-Sync` vb.)
  - TV okunabilirliği için uzun altyazı satır bölme
  - Türkçe karakter denetimi ve isteğe bağlı ASCII dönüşümü
  - `UTF-8`, `UTF-8 (BOM)`, `UTF-16 LE (BOM)` ve `LF` / `CRLF` dışa aktarma

> **Not:** `.elf` çalıştırılabilir ikili formatıdır; altyazı dosyası değildir. PS5/Konsol Uyarlama özelliği çıktıyı uyumlu açık dil dosyası (`_ps5_<dil>.<uzantı>`) olarak kaydeder.

## Kurulum
1. [**OyunYama-v1.0.0.apk dosyasını tek tıkla indirin**](https://github.com/drvedatdemirci/OyunYama/raw/main/releases/OyunYama-v1.0.0.apk) (6.0 MB).
2. İndirilen dosyayı Android telefonunuzda açarak kurun (gerekirse *"Bu kaynaktan yüklemeye izin ver"* seçeneğini açın).

## Doğrulama
- `gradle lintDebug` → `0` hata
- `gradle testDebugUnitTest` → `18/18` geçti (birim testler + Robolectric API 24 & API 34)
- `apksigner verify` → Geçerli (APK Signature Scheme v2)
