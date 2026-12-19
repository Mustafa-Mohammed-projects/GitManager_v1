# GitManager

تطبيق Android (Kotlin + Jetpack Compose) لإدارة مستودعات GitHub: مستودعات، رفع/تعديل/حذف ملفات، فروع، commits، Pull Requests، Issues.

## البناء على GitHub Actions
1. ارفع هذا المجلد كاملاً إلى مستودع جديد (فرع `main`).
2. يبدأ workflow «Build APK» تلقائياً؛ حمّل `app-debug` و`app-release` من Artifacts.
3. لا حاجة لـ `gradlew`: الـ workflow يثبّت Gradle 8.7 بنفسه.

## توقيع Release APK (اختياري لكن مُوصى به)
بدون إعداد، يُوقَّع الـ release بمفتاح debug (قابل للتثبيت). للتوقيع بمفتاحك:
```bash
keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias gitmanager
base64 -w0 release.jks   # انسخ الناتج
```
ثم أضِف في Settings ← Secrets and variables ← Actions:
`KEYSTORE_BASE64` (الناتج أعلاه) • `KEYSTORE_PASSWORD` • `KEY_ALIAS` • `KEY_PASSWORD`.
احتفظ بملف `release.jks` في مكان آمن (لا ترفعه للمستودع).

## التوكن
الصلاحيات: `repo` + `delete_repo` + `workflow` (Classic PAT). التطبيق يختبر التوكن ويعرض الصلاحيات الناقصة قبل الحفظ.
