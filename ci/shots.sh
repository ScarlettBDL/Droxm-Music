set -x
mkdir -p /tmp/media shots
i=0
for spec in "Neon Nights|The Radios|0x8844aa" "Paper Planes|The Radios|0x8844aa" "Cold Coffee|Lime Club|0x227766" "Sunday Drive|Lime Club|0x227766" "Red Door|Marta Sol|0xaa3333" "Static|Northern Kid|0x224488" "Glass Garden|Velvet Fox|0xbb7722" "Midnight Bus|Otto|0x555577"; do
  i=$((i+1)); IFS='|' read -r t a c <<< "$spec"
  ffmpeg -loglevel error -y -f lavfi -i "color=c=$c:s=600x600" -vf "drawbox=x=90:y=90:w=220:h=220:color=white@0.6:t=fill,drawbox=x=260:y=250:w=240:h=240:color=black@0.35:t=fill" -frames:v 1 /tmp/c.jpg
  ffmpeg -loglevel error -y -f lavfi -i sine=frequency=$((200+i*40)):duration=150 -i /tmp/c.jpg -map 0 -map 1 -c:a libmp3lame -b:a 64k -c:v copy -id3v2_version 3 -metadata title="$t" -metadata artist="$a" -metadata album="$a LP" -disposition:v attached_pic /tmp/media/$i.mp3
done
adb push /tmp/media/. /sdcard/Music/
for f in 1 2 3 4 5 6 7 8; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/$f.mp3; done
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant com.droxm.musica android.permission.READ_MEDIA_AUDIO
adb shell pm grant com.droxm.musica android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n com.droxm.musica/.MainActivity
sleep 20
tap() { # toca el primer nodo cuyo texto o descripción sea $1
  adb shell uiautomator dump /sdcard/ui.xml; adb pull /sdcard/ui.xml /tmp/ui.xml
  xy=$(python3 - "$1" <<'PY'
import sys, re, xml.etree.ElementTree as E
for n in E.parse('/tmp/ui.xml').iter('node'):
    if sys.argv[1] in (n.get('text'), n.get('content-desc')):
        x1,y1,x2,y2 = map(int, re.findall(r'\d+', n.get('bounds'))); print((x1+x2)//2, (y1+y2)//2); break
PY
)
  [ -n "$xy" ] && adb shell input tap $xy || echo "NOTFOUND $1"
  sleep 4
}
shot() { # además de la captura, imprime en el log qué hay en pantalla y dónde
  adb exec-out screencap -p > shots/$1.png
  rm -f /tmp/ui.xml; adb shell rm -f /sdcard/ui.xml; adb shell uiautomator dump /sdcard/ui.xml; adb pull /sdcard/ui.xml /tmp/ui.xml
  python3 - "$1" <<'PY'
import sys, xml.etree.ElementTree as E
for n in E.parse('/tmp/ui.xml').iter('node'):
    label = n.get('text') or n.get('content-desc')
    if label: print('UI', sys.argv[1], n.get('package').split('.')[-1], repr(label), n.get('bounds'))
PY
}
shot 1-inicio
tap "Neon Nights"; shot 2-miniplayer
adb shell input tap 450 1872; sleep 5; shot 3-player
tap "Cola de reproducción"; shot 4-cola
adb shell input swipe 99 941 99 1105 900; sleep 4; shot 4a-cola-tras-arrastrar
tap "Aleatorio"; tap "Reproducción infinita"; tap "Quitar de la cola"; shot 4b-cola-tras-quitar
adb shell input keyevent 4; sleep 3; shot 4c-player
adb shell input keyevent 4; sleep 3; shot 4d-cerrado
tap "Explorar"; shot 4e-explorar
tap "Biblioteca"; shot 4f-biblioteca
tap "Buscar"; shot 5-buscar
tap "Canciones, artistas o álbumes"; adb shell input text "beach%sbunny"; sleep 12; adb shell input keyevent 4; sleep 3; shot 6-resultados
tap "Inicio"; tap "Iniciar sesión"; sleep 20; shot 7-login
tap "Cerrar"; shot 8-tras-login
adb logcat -d | grep -A30 "FATAL EXCEPTION" | sed "s/^/CRASH /"
echo FIN
