#!/system/bin/sh
MODDIR=${0%/*}
PKG=com.custom.glassfp
SVC_FULL=com.custom.glassfp/com.custom.glassfp.TouchDetectorOverlayService
SVC_SHORT=com.custom.glassfp/.TouchDetectorOverlayService
# No log file and no log output: the watchdog stays silent.
log_msg() {
  :
}

# Returns 0 if the colon-separated list $1 contains our service.
has_service() {
  case ":$1:" in
    *":$SVC_FULL:"*|*":$SVC_SHORT:"*) return 0 ;;
  esac
  return 1
}

# Prints list $1 with our service appended if missing; preserves all other services.
add_service() {
  cur=$1
  if [ -z "$cur" ] || [ "$cur" = "null" ]; then
    echo "$SVC_FULL"
  elif has_service "$cur"; then
    echo "$cur"
  else
    echo "$cur:$SVC_FULL"
  fi
}

# Prints list $1 without our service; preserves all other services.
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

current_user() {
  u=$(am get-current-user 2>/dev/null | tr -d '\r')
  case "$u" in
    ''|*[!0-9]*) u=0 ;;
  esac
  echo "$u"
}

is_bound() {
  dumpsys accessibility 2>/dev/null | grep -A 12 -i "Bound services" | grep -q -i -E "com\.custom\.glassfp|Fingerprint's|Fingerprints"
}

ensure_service() {
  user=$(current_user)
  cur=$(settings --user "$user" get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
  new=$(add_service "$cur")
  if [ "$new" != "$cur" ]; then
    settings --user "$user" put secure enabled_accessibility_services "$new"
    log_msg "enabled accessibility service for user $user"
  fi
  enabled=$(settings --user "$user" get secure accessibility_enabled 2>/dev/null | tr -d '\r')
  if [ "$enabled" != "1" ]; then
    settings --user "$user" put secure accessibility_enabled 1
  fi
}

rebind_service() {
  user=$(current_user)
  cur=$(settings --user "$user" get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
  rest=$(remove_service "$cur")
  if [ -z "$rest" ]; then
    settings --user "$user" delete secure enabled_accessibility_services
  else
    settings --user "$user" put secure enabled_accessibility_services "$rest"
  fi
  sleep 1
  ensure_service
}

grant_permissions() {
  user=$(current_user)
  pm enable --user "$user" "$PKG" >/dev/null 2>&1
  pm grant --user "$user" "$PKG" android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1
  dumpsys deviceidle whitelist +"$PKG" >/dev/null 2>&1
  appops set --user "$user" "$PKG" SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1
  appops set --user "$user" "$PKG" MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
  appops set --user "$user" "$PKG" RUN_IN_BACKGROUND allow >/dev/null 2>&1
  appops set --user "$user" "$PKG" RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1
  am set-standby-bucket "$PKG" active >/dev/null 2>&1

  # On Magisk, grant this module's app root access if no policy exists yet.
  # An explicit existing user decision is preserved.
  if [ -d /data/adb/magisk ] && command -v magisk >/dev/null 2>&1; then
    app_uid=$(pm list packages -U --user "$user" "$PKG" 2>/dev/null | sed -n "s/^package:com\.custom\.glassfp uid:\([0-9][0-9]*\).*/\1/p" | head -n 1)
    case "$app_uid" in
      ''|*[!0-9]*) ;;
      *)
        magisk --sqlite "INSERT OR IGNORE INTO policies (uid,policy,until,logging,notification) VALUES($app_uid,2,0,1,0)" >/dev/null 2>&1
        ;;
    esac
  fi
}

notify_reload() {
  am broadcast --user "$(current_user)" -a com.custom.glassfp.ACTION_RELOAD_MONITOR -p "$PKG" >/dev/null 2>&1
}

module_gone() {
  [ -f "$MODDIR/disable" ] || [ -f "$MODDIR/remove" ] || [ ! -d "$MODDIR" ]
}

# Sourcing this file (unit tests) only defines functions.
[ -n "$FINGERPRINTS_SOURCE_ONLY" ] && return 0 2>/dev/null

if [ "$1" = "rearm" ]; then
  grant_permissions
  ensure_service
  if ! is_bound; then
    rebind_service
  fi
  exit 0
fi

(
  while [ "$(getprop sys.boot_completed)" != "1" ]; do
    module_gone && exit 0
    sleep 2
  done

  # Wait for the primary user to unlock so credential storage and /sdcard are available.
  while :; do
    module_gone && exit 0
    if [ -d /sdcard/Android ] || [ -d /data/media/0/Android ]; then
      state=$(am get-started-user-state 0 2>/dev/null)
      [ "$state" = "RUNNING_UNLOCKED" ] && break
      if [ -z "$state" ] && [ -d /sdcard/Android ]; then break; fi
    fi
    sleep 3
  done

  grant_permissions
  ensure_service

  tries=0
  while [ "$tries" -lt 5 ]; do
    sleep 3
    if is_bound; then
      log_msg "service bound"
      break
    fi
    tries=$((tries + 1))
  done
  if [ "$tries" -ge 5 ]; then
    log_msg "service not bound; rebinding"
    rebind_service
  fi
  notify_reload

  is_locked_awake() {
    dumpsys power 2>/dev/null | grep -q "mWakefulness=Awake" || return 1
    dumpsys window policy 2>/dev/null | grep -q "showing=true"
  }

  last_user=$(current_user)
  while :; do
    sleep 300
    module_gone && exit 0
    # Never spawn settings/content app_process VMs while the user is on the awake lockscreen.
    if is_locked_awake; then
      continue
    fi
    user=$(current_user)
    if [ "$user" != "$last_user" ]; then
      grant_permissions
      last_user=$user
    fi
    cur=$(settings --user "$user" get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
    if ! has_service "$cur"; then
      log_msg "watchdog: restoring accessibility service"
      ensure_service
    else
      enabled=$(settings --user "$user" get secure accessibility_enabled 2>/dev/null | tr -d '\r')
      [ "$enabled" = "1" ] || settings --user "$user" put secure accessibility_enabled 1
    fi
  done
) &
