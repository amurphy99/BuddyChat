# BuddyChat // docs

This directory contains all documentation for this codebase.




## `communication-protocol`

This contains markdown files describing the contracts between the backend and this robot governing how they communicate.

- [Backend Client](communication-protocol/client-protocol.md): This file is read-only for us -- it was copied directly from the backend repository on `2026/09/14`. This is our knowledge of how to communicate with the backend. It can only be updated in larger updates/iterations that we plan ahead (e.g., adding a new feature exclusive to the camera control stuff like we did already).

- [Buddy Media](communication-protocol/buddy-media-protocol.md): This is where we track changes that we make to **this** repository and the application here. As we develop things further and add more features/functionality, we change this document. This is then given to the backend repository where it is used as an auxiliary file with it's own copy of `client-protocol.md`.

