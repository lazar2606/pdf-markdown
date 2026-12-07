# Встроенные языковые модели

Неизменённые модели Tesseract LSTM из [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast),
получены 2026-10-24. Лицензия Apache-2.0 включена в [LICENSE](LICENSE).
Используются с `OEM_LSTM_ONLY`; источники моделей:

- [eng.traineddata](https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/eng.traineddata)
- [rus.traineddata](https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/rus.traineddata)

| Ресурс | Размер, байт | SHA-256 |
| --- | --- | --- |
| eng.traineddata | 4113088 | 7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2 |
| rus.traineddata | 3861738 | e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225 |

Модели читаются из classpath без сетевых запросов, установки и извлечения на диск.
Нативные библиотеки Tesseract/Leptonica поставляются отдельно как Maven-зависимость
`org.bytedeco:tesseract-platform:5.5.3-1.5.14`. Копии лицензий движков находятся
в `META-INF/licenses/ocr/`; сведения об остальных зависимостях — в их Maven POM
и исходных проектах.
