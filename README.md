# Net Ses 3.2 Professional HD
Çevrimdışı MP3 kaydı ve canlı ses filtreleme. Android 10+; ARM64 ve x86_64.
Kayıtlar önceki sürümle aynı konumda, Download/Net Ses Kayıt klasöründedir.
Mikrofon izni gerekir; arka plan kaydı için görünür sistem bildirimi ve mikrofon ön plan servisi kullanılır. Uygulama açılmadan mikrofon otomatik başlatılmaz.
İnternet, reklam, telemetri ve sunucu bağımlılığı yoktur. Uygulama verilerinin yedeği devre dışıdır. Download klasöründeki dosyalar kullanıcı ve diğer yetkili uygulamalar tarafından erişilebilir; bu dosyalar uygulama tarafından şifrelenmez.
Kesinti halinde yazılmış MP3 kareleri yeniden açılışta kurtarılmaya çalışılır. Son saniyeler kaybolabilir. Zorla durdurma, mikrofonun başka uygulama tarafından kullanılması veya cihaz kapanması kaydı durdurabilir.
CI: gizlilik manifesti, FFT sayısal testi, APK arşivi, imza ve izin kontrolü. Derleme Debug imzalıdır; kalıcı dağıtım için kullanıcıya ait release keystore gerekir.
Fiziksel Android 17 cihazında kayıt, kilit ekranı, filtre, oynatma ve kesinti kurtarma testleri ayrıca yapılmalıdır.


## 2.0 Professional
- RNNoise 0.2 (Xiph, BSD-2-Clause) pretrained model: 48 kHz 10 ms frames, fully on-device; compiled model included in both native ABIs. Source archive fixed by SHA-256. No downloads or network permission at runtime. See https://github.com/xiph/rnnoise/releases/tag/v0.2 and the packaged license. If native loading is unavailable, adaptive DSP remains active and status displays fallback.
- Adaptive spectral suppression is speech-probability guided after the neural stage; hum and hiss filters, additive sound profiles, EQ and peak limiter retained. Neural and FFT buffering plus Android routing add latency; output uses low-latency mode where supported and nonblocking writes. Bluetooth delay is hardware-dependent.
- Dedicated bounded MP3 writer (256 × 512 PCM samples, about 2.73 s): writes and syncs away from capture, drains on stop, reports overflow instead of silently dropping recording frames. Monitor frames can be skipped if playback back-pressures. Existing pending-file recovery remains.
- Sound profiles and all ten sliders stored locally in private preferences, without automatic microphone activation at launch.
- CI additionally runs actual RNNoise native inference on synthetic noise, verifies PCM queue ordering/drain/overflow, builds native Android targets and checks their APK presence. Real speech quality, routing, latency, screen-lock recovery and Android 17 behavior still require hardware testing.


## 2.1 clarity and continuity correction
- Removed aggressive post-neural spectral gating. RNNoise mixes smoothly with a time-aligned direct signal (maximum 82% neural); zero denoising is a delayed direct signal. Soft adaptive spectral filtering is only a fallback.
- No hard voice gate, slowly varying level compensation, narrow hum filters, smoother EQ transitions and preserved speech presence frequencies. Prefer unprocessed phone mic capture with voice-recognition fallback.
- MP3 192 kbps mono at 48 kHz; monitor FIFO retains partial writes and has a bounded size. Capture and MP3 queue remain independent of monitor backpressure.
- Regression tests cover quiet voiced synthetic harmonics, zero-denoise alignment, fallback and partial monitor writes. The user's private sample is not included in source or CI. Actual voice recordings, headphone routing and Android 17 must still be checked on physical hardware.

## 3.0 Professional HD
Adaptive six-band residual mask with soft voice confidence, stationary-noise tracking and wind reduction; smooth neural strength and distant-mode gain. Optional Android acoustic echo cancellation only for speaker monitoring when supported; headphones remain phone-mic-only. MP3 HD 256 kbps or 48 kHz mono PCM16 lossless WAV, selectable before recording; existing files remain readable. WAV headers are updated at each sync and recovered after interruption (RIFF 4 GB limit). MP3/WAV capture is separated from disk IO with a 512-frame 5.46-second bounded queue. No network runtime permission or user sample in CI. Generated Turkish TTS fixture used for regression alongside synthetic tests. Real-device Android 17, battery, Bluetooth and long-duration tests remain required. Files in Downloads are not encrypted; a permanent release signing key must be supplied separately.

Owner release signing is optional using GitHub Actions repository secrets NETSES_KEYSTORE_B64, NETSES_KEYSTORE_PASSWORD, NETSES_KEY_ALIAS and NETSES_KEY_PASSWORD, set by the repository owner. Never commit a keystore or password. Without all four secrets, CI produces a debug APK.

3.0 phase-preserving revision: neural estimate controls a smoothed magnitude mask on time-aligned direct PCM rather than mixing two waveforms, retaining original phase and reducing comb-filter risk. CI uses scale-invariant SNR for both sides of generated speech comparison.

## 3.1 private recording
Select Şifreli WAV in the format button. AES-256-GCM encrypted 32 KiB PCM blocks are written directly to the app no-backup directory; per-block random IV, file identity, index and length authenticated, authenticated terminal record. Interrupted partial records are recovered only after authentication. Plain WAV header is synthesized at playback; MediaDataSource decrypts on demand in memory. No plaintext temporary audio file. Normal MP3/WAV recordings remain in Downloads and are not encrypted. Android Keystore key is local to this install; clearing app data/uninstalling may irreversibly lose private recordings. The key is not credential/biometric gated and this does not protect an unlocked compromised device. Host tests cover roundtrip, seek, wrong key, tamper and interrupted record recovery; Android hardware Keystore and playback must be tested on device.

Device verification: CI compiles an instrumentation APK (Net-Ses-Device-Test), not executed in CI. On a connected Android device with the matching debug APK installed: install the test APK using adb and run adb shell am instrument -w com.olgun.netses.test/androidx.test.runner.AndroidJUnitRunner. It exercises the actual Android Keystore and MediaPlayer with a generated tone. Real microphone, Bluetooth routing, battery and screen-lock recording still require hands-on test.

## 3.2 signing and runtime verification
- Windows owner-side setup: download scripts/setup-release-signing.ps1 from this repository, install Java JDK and GitHub CLI, authenticate using gh auth login, then run the script in a trusted PowerShell session. It creates/reuses a local PKCS12 file under your user profile, requires confirmation of backup, sends the four signing values directly through GitHub CLI stdin, and refuses to overwrite pre-existing signing secrets. -StartBuild optionally dispatches an owner-signature-required build. The private key stays in your control; never paste passwords into chat, issues or commits. If a secret installation is interrupted, resolve the partial secret set using GitHub settings before retrying.
- CI performs a disposable-key release-signature smoke test; that key and APK are never distributed. Owner signing is only used if all four owner secrets exist. A partial set or explicit require_release without secrets fails closed. The downloadable package includes signing-status.txt.
- The separate Net-Ses-Device-Test package includes matching debug and instrumentation APKs and a PowerShell adb helper. It does not uninstall existing apps; never uninstall to resolve signing mismatch without preserving recordings. An Android 17 API 37 emulator job runs Keystore/MediaPlayer and native audio/privacy instrumentation. Physical Samsung hardware, actual microphone routing and Bluetooth cannot be certified by emulator tests.

## 4.0 Professional AI Studio
- New phase-preserving mask: aligned neural and dry spectra, bin noise tracking, soft speech confidence, quick speech onset recovery. Automatic gain is explicitly selected by leveling profiles, rather than always applied. Neutral mode retains original PCM amplitude and waveform after fixed delay, apart from peak protection. Profile changes do not activate the microphone without the Listen or Record action.
- Monitor-only FIFO reduced from 4096 to 2048 samples; output buffer respects Android minimum. Actual latency depends on device routing, particularly wireless audio.
- Portable backup for selected encrypted WAV: user chooses local document, sets a unique password (12+ characters); PBKDF2-HMAC-SHA256 with 600,000 iterations and random 128-bit salt, AES-256-GCM authenticated sequential blocks and required end marker. Import authenticates entire stream before publishing to app-local Keystore encrypted storage. No plaintext audio files or exported Android key. Password is not recoverable. Incomplete export is invalid; never delete original before checking restore. Local-only document picker; storage provider behavior is outside app control.
- SDK 37 and AGP 9.1.1 / Gradle 9.3.1. CI verifies native and JVM tests, neutral waveform, prior Turkish TTS fixture regression, backup tamper/incorrect-password rejection, actual Android 17 emulator Keystore/backup/playback. Physical mic, Bluetooth, real language corpus, power and one-hour recording still require hands-on validation. Owner signing secrets must still be provisioned by owner. Do not uninstall before exporting and verifying private recordings.

## 4.1
- Removed the two backup buttons from the main screen (encrypted WAV storage and backup library remain intact). Tap Kayıtlar once or twice to close the selected playback, clear selection and reset transport without deleting any recording or interrupting capture.
- Uzak Ses / Toplantı / Diğer Ses share one equal-width, single-line row with text autosizing.
- Diğer Ses prioritizes environmental sounds using a complementary confidence-weighted RNNoise spectral mask; it disables speech-enhancement profiles automatically but can combine with hum/hiss controls. This is local soft attenuation, not complete human/non-human source separation. Native failure falls back to the dry signal. Existing listening and recording are not restarted by a profile change.
