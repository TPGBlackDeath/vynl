p = 'android/app/src/main/AndroidManifest.xml'
s = open(p, encoding='utf-8').read()
flt = '''<intent-filter>
    <action android:name="android.intent.action.SEND" />
    <category android:name="android.intent.category.DEFAULT" />
    <data android:mimeType="text/plain" />
</intent-filter>
</activity>'''
assert '</activity>' in s
s = s.replace('</activity>', flt, 1)
perm = '<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />\n</manifest>'
s = s.replace('</manifest>', perm, 1)
open(p, 'w', encoding='utf-8').write(s)
print(s)
