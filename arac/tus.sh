#!/bin/bash
# tus.sh goruntu.png TUŞ... : her tuştan önce Suare önde mi bakar, sonunda ekran görüntüsü alır (1280 px).
# Tamam (DPAD_CENTER) göndermeden önce odağı ayrı bir görüntüyle doğrula.
D=${SUARE_TV:?SUARE_TV=adres:5555 ver}; o=$1; shift; c=""
for k in "$@"; do c="$c dumpsys window | grep mCurrentFocus | grep -q com.suare.launcher || exit 1; input keyevent KEYCODE_$k; sleep 0.3;"; done
[ -n "$c" ] && { adb -s $D shell "$c" </dev/null || echo "Suare onde degil"; }
sleep 1.2; adb -s $D exec-out screencap -p </dev/null > "$o"; sips -Z 1280 "$o" >/dev/null
