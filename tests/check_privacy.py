import xml.etree.ElementTree as ET
from pathlib import Path
ns = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse('app/src/main/AndroidManifest.xml').getroot()
allowed = {'android.permission.RECORD_AUDIO','android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_MICROPHONE','android.permission.POST_NOTIFICATIONS','android.permission.WAKE_LOCK'}
assert {p.get(ns+'name') for p in manifest.findall('uses-permission')} == allowed
application = manifest.find('application')
assert application.get(ns+'allowBackup') == 'false'
assert application.get(ns+'usesCleartextTraffic') == 'false'
service = application.find('service')
assert service.get(ns+'exported') == 'false'
assert service.get(ns+'foregroundServiceType') == 'microphone'
for src in Path('app/src/main/java').rglob('*.java'):
    for token in ['java.net.', 'android.webkit.', 'okhttp', 'com.google.firebase']:
        assert token not in src.read_text(), (src, token)
print('Privacy and microphone service checks passed')
