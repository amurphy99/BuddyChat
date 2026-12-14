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
./adb shell ls /sdcard/Configs/Applications/com.example.buddychat_v2
```

The first command creates the folder if it doesn't exist yet. The last one lists the files in our app's folder on the robot, to check that `config.json` arrived.

> *More info on pages 22-24 of the [user guide](../user-guide/User_guide_2.4.pdf), and in our markdown copy: [5. Open an App from the BuddyCore Menu](../user-guide/sections/05-buddycore-menu.md), which lists every key and its values.*






<!-- ================================================================================ -->
<!-- "Companion" File -->
<!-- ================================================================================ -->
<br><br>

## "Companion" File: `buddychat_v2.json`

The second level is a "Companion" **domain** file ([our most recent version of this file](2026-12/buddychat_v2.json)). Companion is Buddy's autonomous mode: it decides what Buddy does next, such as reacting to a touch, listening after "OK Buddy", or opening an app. This file adds a "mission" that opens our app. It sets:

* the voice commands that open the app (`speechTriggers`)
* the app's priority when it opens (`priority`) and while it runs (`waitForEndOfPriority`)


### Permissions
This file is what gives us permission for using the microphone (on top the normal permissions, we need to take control of it over the systems usage if we want to send audio to the backend).

Using `"waitForEndOfPriority": "WAKE_UP"` is what should let the app record from the microphone itself. The user guide requires it for such apps on BuddyOS >= 1.5 (page 30).


### **Location**
On Buddy, the file must be in `/sdcard/Configs/Users/Default/Companion/Domains/`, beside Blue Frog's own domain files such as `telebuddy.json`. Its name can be anything ending in `.json`. The user guide says `Domain/` (no *s*), and a file there is never read: ours sat there from 2026-12-07 to 2026-12-14 with no effect.

When connected to the robot, to push this file we use these commands inside of the `platform-tools` directory:

```bash
./adb push "<path/to/file>/buddychat_v2.json" /sdcard/Configs/Users/Default/Companion/Domains/buddychat_v2.json
./adb shell ls /sdcard/Configs/Users/Default/Companion/Domains
```

The second command lists the domain files on the robot. Then restart Buddy from its menu, and as soon as its home screen is back, check that Companion read our file. One of the lines must end in `buddychat_v2.json`:

```bash
./adb connect <robot-ip>:5555
./adb shell "logcat -d | grep 'Add domain from sdcard'"
```

If it prints nothing, the start-up lines have already left Buddy's log: restart again and run it sooner. To find a file on the robot, search from `/sdcard/` with the trailing slash, since `/sdcard` is a link: `./adb shell "find /sdcard/ -name telebuddy.json"`.


> *More info on pages 26-30 of the [user guide](../user-guide/User_guide_2.4.pdf), and in our markdown copy: [7. Integrate Your App with Companion](../user-guide/sections/07-companion-integration.md), which explains every key and when to change it.*












<!-- ================================================================================ -->
<!-- Other Documentation -->
<!-- ================================================================================ -->
<br><br>
<br><br>

## Other Documentation


<!-- -------------------------------------------------------------------------------- -->
<!-- ADB Stuff / Connecting to the robot -->
<!-- -------------------------------------------------------------------------------- -->

<details closed><summary>Using <code>adb</code> (<code>platform-tools</code>) & connecting to Buddy</summary>

To run any of these `adb` commands, first start up a terminal session in the `platform-tools` folder (you can right click it and say like "open terminal window" or something).

To connect to the robot, make sure **Buddy is on the same Wi-Fi network as your computer**. Then in Buddy's menu, you can find what it's IP address on your Wi-Fi network is, and that is what you will use to replace the `<robot-ip>` placeholder in the connect command. To connect, just use:

```bash
./adb connect <robot-ip>:5555
```

Then to double check that you are connected, just run:
```bash
./adb devices
```

`./adb devices` should list `<robot-ip>:5555` as `device`.


<hr>

</details>





<!-- -------------------------------------------------------------------------------- -->
<!-- Other Documentation -->
<!-- -------------------------------------------------------------------------------- -->

<details closed><summary>Other Documentation</summary>

* [`docs/README.md`](../../README.md): the map of the `docs/` folder, including this one.
* [`plans.md`](../../notes/plans.md): the robot-setup checklist, which says whether each file is on the robot yet, and the next test session.

</details>


