#!/system/bin/sh
SVC_FULL=com.custom.glassfp/com.custom.glassfp.TouchDetectorOverlayService
SVC_SHORT=com.custom.glassfp/.TouchDetectorOverlayService

remove_service() {
  out=""
  old_ifs=$IFS
  IFS=:
  for item in $1; do
    case "$item" in
      ""|null|"$SVC_FULL"|"$SVC_SHORT") ;;
      *)
        if [ -z "$out" ]; then out=$item; else out=$out:$item; fi
        ;;
    esac
  done
  IFS=$old_ifs
  echo "$out"
}

users=$(pm list users 2>/dev/null | sed -n 's/.*UserInfo{\([0-9]*\):.*/\1/p')
[ -n "$users" ] || users=0

for user in $users; do
  cur=$(settings --user "$user" get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
  [ "$cur" = "null" ] && cur=""
  new=$(remove_service "$cur")
  if [ "$new" != "$cur" ]; then
    if [ -z "$new" ]; then
      settings --user "$user" delete secure enabled_accessibility_services
    else
      settings --user "$user" put secure enabled_accessibility_services "$new"
    fi
  fi
done

dumpsys deviceidle whitelist -com.custom.glassfp >/dev/null 2>&1
rm -f /data/adb/fingerprints_root.log
