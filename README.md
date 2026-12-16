# Net Ses 1.1
Çevrimdışı MP3 kaydı ve canlı ses filtreleme. Android 10+; ARM64 ve x86_64.
Kayıtlar önceki sürümle aynı konumda, Download/Net Ses Kayıt klasöründedir.
Mikrofon izni gerekir; arka plan kaydı için görünür sistem bildirimi ve mikrofon ön plan servisi kullanılır. Uygulama açılmadan mikrofon otomatik başlatılmaz.
İnternet, reklam, telemetri ve sunucu bağımlılığı yoktur. Uygulama verilerinin yedeği devre dışıdır. Download klasöründeki dosyalar kullanıcı ve diğer yetkili uygulamalar tarafından erişilebilir; bu dosyalar uygulama tarafından şifrelenmez.
Kesinti halinde yazılmış MP3 kareleri yeniden açılışta kurtarılmaya çalışılır. Son saniyeler kaybolabilir. Zorla durdurma, mikrofonun başka uygulama tarafından kullanılması veya cihaz kapanması kaydı durdurabilir.
CI: gizlilik manifesti, FFT sayısal testi, APK arşivi, imza ve izin kontrolü. Derleme Debug imzalıdır; kalıcı dağıtım için kullanıcıya ait release keystore gerekir.
Fiziksel Android 17 cihazında kayıt, kilit ekranı, filtre, oynatma ve kesinti kurtarma testleri ayrıca yapılmalıdır.
