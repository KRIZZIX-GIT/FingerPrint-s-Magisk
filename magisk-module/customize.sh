#!/system/bin/sh
ui_print "****************************************"
ui_print " FingerPrint-s (Magisk Edition) v2.9"
ui_print "****************************************"

if [ -z "$API" ]; then
  API=$(getprop ro.build.version.sdk)
fi
if [ "$API" -lt 35 ]; then
  ui_print "! Warning: this module targets Android 15-18 (API 35+)."
  ui_print "! Detected API $API. Continuing anyway."
fi

set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755

ui_print "- Reboot to activate; no manual Accessibility setup needed."
