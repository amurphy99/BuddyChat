# BuddyChat // `docs/`

This directory contains all documentation for this codebase.


## Directory Contents

Entries marked `[ignored]` are git-ignored: they exist only in a local checkout, never in
the repository. An ignored folder's contents are ignored too.

```diff
docs/
 ├── README.md                               # Directory map
 ├── agent-guidelines/                       # [ignored] Agent rules, linked from CLAUDE.local.md
 │   ├── code_organization.md                # Where code, constants, build config, and docs go
 │   ├── coding_style.md                     # Formatting, alignment, comments, logging
 │   └── error_handling.md                   # Validation, exceptions, fallbacks, failure logging
 ├── buddy-docs/                             # Buddy robot and BuddySDK reference material
 │   ├── buddy-config/                       # Robot /sdcard/Configs/ files (guide pp. 22-30)
 │   │   ├── README.md                       # What each file does, and how to push it to Buddy
 │   │   ├── 2026-12/                        # Current, for app ID com.example.buddychat_v2
 │   │   │   ├── buddychat_v2.json           # Companion domain: voice triggers, WAKE_UP priority
 │   │   │   └── config.json                 # App-menu entry: Applications/<app ID>/config.json
 │   │   └── old-config/                     # [ignored] For the old app ID com.example.buddychat
 │   │       ├── buddychat.json              # Voice triggers and priorities (Companion domain)
 │   │       ├── buddychat_OG.json           # Same, but runActivity also names MainActivity
 │   │       ├── config_OG.json              # App-menu entry, Autostart on
 │   │       ├── config_demo.json            # App-menu entry, floating buttons ON_TOUCH
 │   │       └── config_nAuto.json           # App-menu entry, Autostart off
 │   ├── buddy-logs/                         # [ignored] Robot logcats, named *_<date>_<time>.logcat
 │   │   └── old_app_versions/               # Logcats from older app versions
 │   └── user-guide/                         # [ignored] BuddySDK user guide; its own local git repo
 │       ├── User_guide_2.4.pdf              # The guide (v2.4) as Blue Frog ships it
 │       ├── TABLE-OF-CONTENTS.md            # Start here: maps the guide's sections to files
 │       ├── sections/                       # The markdown copy, one file per chapter
 │       └── sdk-2.4.4/                      # Every public API of the BuddySDK 2.4.4 library
 ├── communication-protocol/                 # Contracts with the backend (details below)
 │   ├── buddy-media-protocol.md             # Backend ASR + Video extension, both sides
 │   └── client-protocol.md                  # Backend's chat contract; read-only copy
 └── notes/                                  # Working notes
     ├── plans.md                            # Checklist: what is being tested, broken, or planned
     └── update-plans/                       # [ignored] Older plans, cut down to unbuilt work
         ├── audio-video-navigation-plan.md  # Research notes; later audio/video/navigation work
         └── media-implementation-plan.md    # Head control refactor, command tracking, tests
```


## `communication-protocol`

This contains markdown files describing the contracts between the backend and this robot governing how they communicate.

- [Backend Client](communication-protocol/client-protocol.md): This file is read-only for us -- it was copied directly from the backend repository on `2026/09/14`. This is our knowledge of how to communicate with the backend. It can only be updated in larger updates/iterations that we plan ahead (e.g., adding a new feature exclusive to the camera control stuff like we did already).

- [Buddy Media](communication-protocol/buddy-media-protocol.md): This is where we track changes that we make to **this** repository and the application here. As we develop things further and add more features/functionality, we change this document. This is then given to the backend repository where it is used as an auxiliary file with it's own copy of `client-protocol.md`. It also covers the backend's side of the media features (as the backend reported it on `2026/11/02`) and lists the backend changes still needed; it absorbed `backend-buddy-media.md`, which was the backend's own account of the same features.

