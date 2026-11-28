# Signing key (one time) - needed so updates install over the old app and keep user data

1. Make a key (once, on any computer with Java). KEEP THE FILE AND PASSWORDS SAFE FOREVER:

       keytool -genkeypair -v -keystore r7play-release.jks -alias r7play -keyalg RSA -keysize 2048 -validity 10000

2. Turn it into text:

       base64 -w0 r7play-release.jks > r7play.b64        (Mac: base64 -i r7play-release.jks -o r7play.b64)

3. GitHub repo -> Settings -> Secrets and variables -> Actions -> New repository secret. Add 4 secrets:

       KEYSTORE_BASE64    = whole text of r7play.b64
       KEYSTORE_PASSWORD  = the keystore password
       KEY_ALIAS          = r7play
       KEY_PASSWORD       = the key password

4. Run the workflow. Without these secrets the build now STOPS with a clear error.

If the app is on Google Play with "Play App Signing", Google keeps the real key and this key is the UPLOAD key.
If you already published with a different key, use THAT key (or ask Play Console to reset the upload key).

Users who installed an APK made with the old random keys must uninstall ONCE (their old progress cannot be kept).
After that, every update installs over the old one and keeps everything.
