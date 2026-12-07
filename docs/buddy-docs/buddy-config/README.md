# Buddy Robot App Configuration

There are two main types of configuration files that can be made for each app on buddy. They are saved in two different locations, and they do different things for the app. *The files in `old-config/` are for the old app/robot, left in here for reference.*

| File                                             | What it does                              |
|--------------------------------------------------|-------------------------------------------|
| [      `config.json`](2026-12/config.json      ) | Adds the app to the BuddyCore menu        |
| [`buddychat_v2.json`](2026-12/buddychat_v2.json) | Voice commands + the app's priority level |

> **NOTE:** Once added, Buddy won't actually pick up either file until after rebooting.



<!-- ================================================================================ -->
<!-- Config -->
<!-- ================================================================================ -->
<br><br>

## Configuration File: `config.json`

The first level is a `config.json` file ([our most recent version of this file](2026-12/config.json)). This file allows you to officially **add the app to the menu**, and also lets you configure stuff like how system notifications and system menu visibility is handled while the app is open.

### **Location**
On Buddy, the file must be named `config.json`, in a folder named after the app's package name, inside `/sdcard/Configs/Applications/`. For our app that is:
> `/sdcard/Configs/Applications/com.example.buddychat_v2/config.json`

When connected to the robot, to push this file we use these commands inside of the `platform-tools` directory:

```bash
./adb shell mkdir -p /sdcard/Configs/Applications/com.example.buddychat_v2
./adb push "<path/to/file>/config.json" /sdcard/Configs/Applications/com.example.buddychat_v2/config.json
./adb shell cat /sdcard/Configs/Applications/com.example.buddychat_v2/config.json
```

The first command creates the folder if it doesn't exist yet. The last one prints the file back from the robot, to check that it arrived.

> *More info on pages 22-24 of the [user guide](../user-guide/User_guide_2.4.pdf), and in our markdown copy: [5. Open an App from the BuddyCore Menu](../user-guide/sections/05-buddycore-menu.md), which lists every key and its values.*






<!-- ================================================================================ -->
<!-- "Companion" File -->
<!-- ================================================================================ -->
<br><br>

## "Companion" File: `buddychat_v2.json`

The second level is a "Companion" **domain** file ([our most recent version of this file](2026-12/buddychat_v2.json)). Companion is Buddy's autonomous mode: it decides what Buddy does next, such as reacting to a touch, listening after "OK Buddy", or opening an app. This file adds a "mission" that opens our app. It sets:

* the voice commands that open the app (`speechTriggers`)
* the app's priority when it opens (`priority`) and while it runs (`waitForEndOfPriority`), explained in [Priority Levels](#priority-levels) below


### Permissions
This file is what gives us permission for using the microphone (on top the normal permissions, we need to take control of it over the systems usage if we want to send audio to the backend).

Using `"waitForEndOfPriority": "WAKE_UP"` is what should let the app record from the microphone itself. The user guide requires it for such apps on BuddyOS >= 1.5 (page 30).


### **Location**
On Buddy, the file must be in `/sdcard/Configs/Users/Default/Companion/Domain/`. Its name can be anything ending in `.json`.

When connected to the robot, to push this file we use these commands inside of the `platform-tools` directory:

```bash
./adb shell mkdir -p /sdcard/Configs/Users/Default/Companion/Domain
./adb push "<path/to/file>/buddychat_v2.json" /sdcard/Configs/Users/Default/Companion/Domain/buddychat_v2.json
./adb shell ls /sdcard/Configs/Users/Default/Companion/Domain
```

The first command creates the folders if they don't exist yet. The last one lists the domain files on the robot.


> *More info on pages 26-30 of the [user guide](../user-guide/User_guide_2.4.pdf), and in our markdown copy: [7. Integrate Your App with Companion](../user-guide/sections/07-companion-integration.md), which explains every key and when to change it.*












<!-- ================================================================================ -->
<!-- Other Documentation -->
<!-- ================================================================================ -->
<br><br>
<br><br>

## Other Documentation


<!-- -------------------------------------------------------------------------------- -->
<!-- ADB Stuff -->
<!-- -------------------------------------------------------------------------------- -->

<details closed><summary>Using `adb` (`platform-tools`)</summary>

## Using `adb`

The commands below run `adb` from inside the `platform-tools` directory, on whichever computer is connected to the robot:

* Replace `<path/to/file>` with the folder that holds the file on that computer. *Keep the quotes around it, in case the path has spaces.*

**To connect, the computer and Buddy must be on the same Wi-Fi network.**

```bash
./adb connect <robot-ip>:5555
./adb devices
```

`./adb devices` should list `<robot-ip>:5555` as `device`.

</details>



<!-- -------------------------------------------------------------------------------- -->
<!-- Other Documentation -->
<!-- -------------------------------------------------------------------------------- -->

<details closed><summary>Other Documentation</summary>

* [`docs/README.md`](../../README.md): the map of the `docs/` folder, including this one.
* [`plans.md`](../../notes/plans.md): the robot-setup checklist, which says whether each file is on the robot yet, and the next test session.

</details>


