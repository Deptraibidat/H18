# h18_ptrshim

Clean-room open-source (MIT) x86_64 `version.dll` proxy and `WM_POINTER` emulation shim for running Unity 6 (`6000.x`) Windows games on Wine 10.x (Wine Bug #53847).

## Why
Unity 6's `UnityPlayer.dll` + `Unity.InputSystem.dll` call Win8+ pointer APIs (`EnableMouseInPointer`, `IsMouseInPointerEnabled`, `GetPointerType`, etc.) that are unimplemented in Wine 10.10. This causes clicks and hover events to be ignored even when the cursor moves normally.

## How to rebuild
Requires MinGW-w64 x64 (e.g., [w64devkit](https://github.com/skeeto/w64devkit/releases) extracted to `C:\Users\Hieu\tools\w64devkit`):

```powershell
.\build.ps1
```

Output: `..\..\app\src\main\assets\unity_fixes\h18_ptrshim_x64.dll`

## Debug environment variables
- `H18_PTRSHIM_LOG=1` — write trace logs to `G:\h18_ptrshim.log`.
- `H18_PTRSHIM_MODE=dual` — send `WM_POINTER*` synchronously while keeping `WM_MOUSE*` untouched (default mode replaces `WM_MOUSE*` in-place and promotes back via `DefWindowProcW/A`).
