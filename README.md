# FingerPrint-s (Magisk Edition)

## What's new in v3.5 (final)

- The overlay window stays attached but hidden after unlock, so the next wake does not recreate it.
- The release build writes no logs: all android.util.Log calls are removed, and the module watchdog no longer writes a log file.
- Persistent root readers from v3.3 are unchanged.

## What's new in v2.3

- **46 local animations**: fullscreen effects, ROM-inspired styles, and custom animations, all with live previews and no network access.
- **Speed & Tail**: global playback speed, plus an optional smooth fade-out or accelerated ending after a configurable delay.
- **Eye fullscreen preview**: hide all controls to test the selected animation over the wallpaper.
- **Fingerprint icons**: a catalog of 14 built-in vector icons, custom images/GIFs with circular cropping, and custom emoji or symbols. The optional icon is off by default and hides immediately when the fingerprint sensor is touched, restoring after a failed attempt.


[Русский](#русский) | [English](#english)

---

## Русский

**FingerPrint-s (Magisk Edition)** — root-модуль для **Magisk / KernelSU / APatch**, добавляющий плавную анимацию разблокировки по отпечатку пальца с переходом с экрана блокировки на рабочий стол.

Предназначен для **AOSP / Pixel / LineageOS-based прошивок** (Pixel Stock, Evolution X, LineageOS, crDroid и др.) на **Android 15–18**.

### Основные возможности
- **Установка как системное приложение (`/system/priv-app`)** — без «ограниченных настроек», без ручного включения Спецвозможностей и без ограничений батареи.
- **Автоподъём и watchdog (`service.sh`)** — при каждой перезагрузке модуль сам добавляет приложение в белый список батареи, выдаёт права (`appops` и root в Magisk), включает службу (не затрагивая другие службы) и следит, чтобы она не отключалась.
- **Триггер по реальному сканеру (UDFPS)** — по умолчанию анимация запускается строго по событиям сканера отпечатка (`UdfpsController` / `FingerprintService` / `BiometricScheduler`), без ложных срабатываний в других местах экрана. В настройках (`⚙`) доступен гибридный режим (сканер + узкая фиксированная зона `30dp`, не зависящая от размера эффекта).
- **Автоматические обои экрана блокировки** — подтягиваются через root для эффектов преломления, также можно выбрать фото вручную.
- **Попиксельная калибровка** — точная подгонка позиции `X` / `Y` (включая кнопку «Центр X» `⌖`) и размера эффекта.

### Установка и настройка
1. Скачайте `FingerPrint-s-Magisk-v2.1.zip` из раздела [Releases](https://github.com/KRIZZIX-GIT/FingerPrint-s-Magisk/releases).
2. Установите архив как локальный модуль в **Magisk**, **KernelSU** или **APatch** и перезагрузите телефон.
3. Откройте приложение **Fingerprints** (на KernelSU / APatch выдайте root-доступ при запросе).
4. Выберите эффект анимации, подгоните центр (`X` / `Y` / `⌖`) под ваш сканер и настройте размер эффекта.
5. При желании откройте настройки (`⚙`), чтобы переключить режим триггера (UDFPS / Гибрид) или обновить обои.

---

## English

**FingerPrint-s (Magisk Edition)** is a root-only **Magisk / KernelSU / APatch** module that adds smooth fingerprint unlock animations transitioning seamlessly from the lockscreen to the home screen.

Built specifically for **AOSP / Pixel / LineageOS-based ROMs** (Pixel Stock, Evolution X, LineageOS, crDroid, etc.) on **Android 15–18**.

### Key Features
- **Privileged System Install (`/system/priv-app`)** — no "Restricted Settings" prompts, no manual Accessibility setup, and no aggressive battery restrictions.
- **Boot Auto-Start & Watchdog (`service.sh`)** — automatically whitelists battery optimization, grants required `appops` (and Magisk root), enables the service on every boot without touching other accessibility services, and keeps it alive.
- **Real UDFPS Sensor Trigger** — by default, animations fire strictly on real fingerprint sensor events (`UdfpsController` / `FingerprintService` / `BiometricScheduler`) with zero accidental triggers outside the scanner. A Hybrid mode (UDFPS + fixed `30dp` touch circle, completely decoupled from effect size) is available in Settings (`⚙`).
- **Auto Lockscreen Wallpaper** — automatically reads your lockscreen wallpaper via root for refraction effects, with optional manual photo selection.
- **Pixel-Precise Calibration** — fine `X` / `Y` controls (with one-tap Center X `⌖`) and independent animation size slider.

### Installation & Setup
1. Download `FingerPrint-s-Magisk-v2.1.zip` from [Releases](https://github.com/KRIZZIX-GIT/FingerPrint-s-Magisk/releases).
2. Flash the zip as a local module in **Magisk**, **KernelSU**, or **APatch**, then reboot.
3. Open the **Fingerprints** app (grant root if prompted on KernelSU / APatch).
4. Pick your animation style, align the scanner center (`X` / `Y` / `⌖`), and adjust the effect size.
5. Open Settings (`⚙`) anytime to switch the trigger mode (UDFPS only / Hybrid) or refresh lockscreen wallpaper.

---

### Credits
by **KRIZZIX & GROK**.
