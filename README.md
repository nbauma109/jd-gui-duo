[![Dependabot updates](https://img.shields.io/badge/Dependabot-Updates-025E8C?logo=dependabot&logoColor=white)](https://github.com/nbauma109/jd-gui-duo/network/updates)
[![](https://jitpack.io/v/nbauma109/jd-gui-duo.svg)](https://jitpack.io/#nbauma109/jd-gui-duo)
[![](https://jitci.com/gh/nbauma109/jd-gui-duo/svg)](https://jitci.com/gh/nbauma109/jd-gui-duo)
[![Maven Release](https://github.com/nbauma109/jd-gui-duo/actions/workflows/maven.yml/badge.svg)](https://github.com/nbauma109/jd-gui-duo/actions/workflows/maven.yml)
[![Github Release](https://github.com/nbauma109/jd-gui-duo/actions/workflows/release.yml/badge.svg)](https://github.com/nbauma109/jd-gui-duo/actions/workflows/release.yml)
[![Tests](https://github.com/nbauma109/jd-gui-duo/actions/workflows/tests.yml/badge.svg)](https://github.com/nbauma109/jd-gui-duo/actions/workflows/tests.yml)
[![codecov](https://codecov.io/gh/nbauma109/jd-gui-duo/graph/badge.svg)](https://codecov.io/gh/nbauma109/jd-gui-duo)

Downloads from Github releases :

[![Github Downloads (all releases)](https://img.shields.io/github/downloads/nbauma109/jd-gui-duo/total.svg)]()
[![Github Downloads (latest release)](https://img.shields.io/github/downloads/nbauma109/jd-gui-duo/latest/total.svg)]()

Downloads from Jitpack :

[![Jitpack Downloads](https://jitpack.io/v/nbauma109/jd-gui-duo/month.svg)](https://jitpack.io/#nbauma109/jd-gui-duo)
[![Jitpack Downloads](https://jitpack.io/v/nbauma109/jd-gui-duo/week.svg)](https://jitpack.io/#nbauma109/jd-gui-duo)

Downloads from Sourceforge :

[![Download jd-gui-duo](https://img.shields.io/sourceforge/dt/jd-gui-duo.svg)](https://sourceforge.net/projects/jd-gui-duo/files/latest/download)
[![Download jd-gui-duo](https://img.shields.io/sourceforge/dd/jd-gui-duo.svg)](https://sourceforge.net/projects/jd-gui-duo/files/latest/download)
[![Download jd-gui-duo](https://img.shields.io/sourceforge/dw/jd-gui-duo.svg)](https://sourceforge.net/projects/jd-gui-duo/files/latest/download)
[![Download jd-gui-duo](https://img.shields.io/sourceforge/dm/jd-gui-duo.svg)](https://sourceforge.net/projects/jd-gui-duo/files/latest/download)

[![Download jd-gui-duo](https://a.fsdn.com/con/app/sf-download-button)](https://sourceforge.net/projects/jd-gui-duo/files/latest/download)


<a href="https://sourceforge.net/projects/jd-gui-duo/">
  <img
    src="https://sourceforge.net/cdn/syndication/badge_img/3961310/oss-open-source-excellence-white?achievement=oss-open-source-excellence"
    width="125"
    alt="SourceForge Excellence Award"
  />
</a>

Looking for an Eclipse plugin ? Try [ECD++](https://github.com/nbauma109/ecd)

# jd-gui-duo
A 2-in-1 JAVA decompiler based on JD-CORE v0 and v1.

Initially a duo of decompilers were supported (JD-Core v0 & v1), but now other decompilers are supported with the [transformer-api](https://github.com/nbauma109/transformer-api) project.
JD-Core v0 and v1 are 2 different decompilers rather than 2 different versions of the same one. They use a different algorithm :
 - [JD-Core v0](https://github.com/nbauma109/jd-core-v0) uses byte code pattern matching like [JAD](http://www.kpdus.com/jad.html), the 1st Java decompiler
 - [JD-Core v1](https://github.com/nbauma109/jd-core) uses an analytical algorithm like [Fernflower](https://github.com/fesh0r/fernflower), the 1st analytical decompiler

This project is built on top of original [JD-GUI](https://github.com/java-decompiler/jd-gui) written by [Emmanuel Dupuy](https://github.com/emmanue1).

## Downloads

Portable archives are hosted on [JitPack](https://jitpack.io/p/nbauma109/jd-gui-duo); the Windows installer is hosted on GitHub.

### Stable release

<p>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/2.0.120/jd-gui-duo-2.0.120-windows.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Windows x64 (portable)</a><br>
<a href="https://github.com/nbauma109/jd-gui-duo/releases/download/2.0.120/jd-gui-duo-windows-2.0.120-setup.exe" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Windows x64 (installer)</a><br>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/2.0.120/jd-gui-duo-2.0.120-linux.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Linux x64</a><br>
<a id="download-linux-arm64" href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/2.0.120/jd-gui-duo-2.0.120-linux-arm64.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Linux ARM64 (AArch64)</a><br>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/2.0.120/jd-gui-duo-2.0.120-macos.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> macOS x64 (Intel)</a><br>
<a id="download-macos-arm64" href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/2.0.120/jd-gui-duo-2.0.120-macos-arm64.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> macOS ARM64 (Apple Silicon)</a>
</p>

### Bleeding edge (Jitpack master-SNAPSHOT)

Latest development build; may be unstable.

<p>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/master-SNAPSHOT/jd-gui-duo-master-SNAPSHOT-windows.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Windows x64 (portable)</a><br>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/master-SNAPSHOT/jd-gui-duo-master-SNAPSHOT-linux.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Linux x64</a><br>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/master-SNAPSHOT/jd-gui-duo-master-SNAPSHOT-linux-arm64.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> Linux ARM64 (AArch64)</a><br>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/master-SNAPSHOT/jd-gui-duo-master-SNAPSHOT-macos.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> macOS x64 (Intel)</a><br>
<a href="https://jitpack.io/com/github/nbauma109/jd-gui-duo/jd-gui-duo/master-SNAPSHOT/jd-gui-duo-master-SNAPSHOT-macos-arm64.zip?" target="_blank"><img src="assets/badges/download.svg" width="16" height="16" alt=""> macOS ARM64 (Apple Silicon)</a>
</p>

Windows users can also install with WinGet:

```powershell
winget install --id Nbauma109.JDGUIDuo
```

This installs the latest stable release from the default WinGet source.

Alternatively, Windows users can install the portable version with [Chocolatey](https://community.chocolatey.org/packages/jd-gui-duo) from an elevated PowerShell:

```powershell
choco install jd-gui-duo
```

This installs the latest approved version available from the Chocolatey Community Repository, which may lag behind the latest GitHub release.

# Feature tour

## Supported formats

  * `APK`
  * `DEX`
  * `AAR`
  * `CLASS`
  * `EAR`
  * `JAR`
  * `JAVA`
  * `JMOD`
  * `KAR`
  * `WAR`
  * `ZIP`

## Open Type

After opening a jar, APK or similar archive, click 'Open Type' to decompile a class (tip: use $ to match the end of the class name)

![image](https://javadecompiler.org/jd-gui-duo/open-type.png)

## Open Type Hierarchy

Open Type Hierarchy builds a supertype and subtype tree from the indexes of the currently opened containers. It is useful when a class is spread across several archives or when you want to inspect inheritance without leaving the decompiled view, and if several matching locations exist the location picker lets you choose the target container before opening it.

# Outline tree

Use the outline tree to select decompiled methods :

![image](https://javadecompiler.org/jd-gui-duo/outline-tree.png)

## Maven central

In the Help -> Preferences menu, use search source code on [Maven Central](https://search.maven.org/) if you want to show the original source code, if it's available :

![image](https://javadecompiler.org/jd-gui-duo/maven-central.png)

![image](https://javadecompiler.org/jd-gui-duo/source-code-view.png)

## Maven central search and secured preferences

It is possible to do a maven central search behind a proxy or with a private Nexus repository.

Configure settings in Help -> Secured preferences.

The Proxy panel's **Detect** button uses the JVM's system proxy settings (enabled by the packaged Windows, macOS and Linux launchers), then falls back to `https_proxy`/`HTTPS_PROXY` or `all_proxy`/`ALL_PROXY`, respecting `no_proxy`/`NO_PROXY` for Maven Central. It fills only empty host and port fields, never credentials. Browser-specific proxy profiles and PAC configurations not exposed by the JDK are not detected; enter the proxy manually in those cases. When launching the application directly, pass `-Djava.net.useSystemProxies=true` at JVM startup for desktop proxy detection.

![image](https://javadecompiler.org/jd-gui-duo/secured-preferences.png)

![image](https://javadecompiler.org/jd-gui-duo/secured-preferences-panel.png)

These preferences are protected by a master password that you choose after saving and which will be requested each time you re-open this panel.

You can do a maven search, with or without such settings, depending on when you need them or not :

![image](https://javadecompiler.org/jd-gui-duo/search-maven-central.png)

![image](https://javadecompiler.org/jd-gui-duo/repository-search.png)


## Search

Use the search button to do a search for methods, string constants,...

![image](https://javadecompiler.org/jd-gui-duo/search.png)

The search dialog is index-based and can do more than a plain text lookup. It can search for type, constructor, method, field, string constant and Java module declarations or references, supports `*` and `?` wildcards, and reopens matching entries with highlight information so the relevant occurrences stay marked in the target source view.

## Decompile all classes

Use File -> Save All Sources to decompile all sources into a sources jar (choose a destination directory where you have rights)

![image](https://javadecompiler.org/jd-gui-duo/save-all.png)

## Keyboard shortcuts

 - CTRL+F Find text

![image](https://javadecompiler.org/jd-gui-duo/find-text.png)
 
 - CTRL+L Goto line

![image](https://javadecompiler.org/jd-gui-duo/goto-line.png)

## Key bindings

The Help menu also exposes a dedicated Key Bindings dialog. It lets you remap shortcuts for file actions, navigation, search, outline, line navigation and other commands, restore the defaults when needed, and apply the new bindings across the main window and the incremental find UI without editing configuration files by hand.

## Show byte code

Right-click on a method of the outline tree and select 'Show Byte Code' in the context menu.

![image](https://javadecompiler.org/jd-gui-duo/show-bytecode.png)

![image](https://javadecompiler.org/jd-gui-duo/bytecode-view.png)

To get a visual of the control flow graph that is used by JD-Core v1 for each of the decompilation steps, select one of the menus 'Show Control Flow Graph ...'.
The graph opens in a window of boxes which you can drag with the mouse; the arrows follow them. Moving a loop moves the boxes of its body. Drag the background to scroll, and hold Ctrl (Cmd on macOS) while turning the mouse wheel to zoom.

![image](https://javadecompiler.org/jd-gui-duo/show-cfg.png)

![image](https://javadecompiler.org/jd-gui-duo/cfg.png)


## Method patching

Sometimes one version of JD-Core fails to decompile a method. With **Method Patching** (below the engine list in the preferences, on by default), the method is taken from the other version if possible and a 'Patched from' comment appears :

![image](https://javadecompiler.org/jd-gui-duo/method-patching.png)


## Comparison

A modified version of [JarComp](https://activityworkshop.net/software/jarcomp/index.html) is used to compare the jars and the built-in `DiffPanel` (backed by RSyntaxTextArea) for class comparison.

![image](https://javadecompiler.org/jd-gui-duo/compare.png)

Select the 2 files to compare or drag and drop files into the inputs :

![image](https://javadecompiler.org/jd-gui-duo/select-files.png)

The differences in size and CRC checksums are shown :

![image](https://javadecompiler.org/jd-gui-duo/jar-comparer.png)

Double-click on the row you want to compare :

![image](https://javadecompiler.org/jd-gui-duo/visual-diff.png)

Or alternatively, if the 2 jars are opened, you can open the type you want to compare :

![image](https://javadecompiler.org/jd-gui-duo/compare-popup.png)

If you select no, you will be asked select which file you want to open

![image](https://javadecompiler.org/jd-gui-duo/select-location.png)

## Compare JD-Core V0 vs V1

Besides file-level comparison, the File menu can compare JD-Core V0 and JD-Core V1 for the currently opened class. This opens a side-by-side diff for the two built-in engines, which is useful when investigating decompilation regressions, understanding algorithmic differences between both cores or checking why method patching was necessary.

## Build skeleton generation

When you drag and drop three or more libraries, JD-GUI-DUO can generate a Maven/Gradle build skeleton instead of only opening them. The generator resolves SHA-1 values against Maven Central when possible, falls back to filenames and manifest metadata when it cannot, and opens a generated archive containing `pom.xml`, `build.gradle` and `mvn_deploy.bat`.

## Hyperlinks

The navigable links are shown as underlined portions of text. Single click navigates to definition (no CTRL click, no double click).

## Copy qualified and internal names

The contextual actions also let you copy either the qualified Java name or the JVM internal name of the current type, field or method. This is useful when moving between decompiled source, stack traces, bytecode tools and APIs that expect slash-separated internal names.

## Paste log

Edit -> Paste Log turns the clipboard contents into an in-memory `.log` page. Java stack trace frames are parsed into hyperlinks, so clicking a frame can open the matching decompiled type directly or jump to the reported line number when that information is available in the log.

## Select Decompiler

Choose another decompiler in the preferences window and the class will be decompiled with the newly selected decompiler as soon as you press OK.

![image](https://javadecompiler.org/jd-gui-duo/help-preferences.png)

![image](https://javadecompiler.org/jd-gui-duo/select-decompiler.png)

Click Configure button to choose decompiler settings (each decompiler has a different panel of its own) :

![image](https://javadecompiler.org/jd-gui-duo/configure-decompiler.png)

## Compiler

Compiler reports errors and warnings. Choose whether you want to report them in the Eclipse preferences page.

![image](https://javadecompiler.org/jd-gui-duo/help-eclipse-preferences.png)

![image](https://javadecompiler.org/jd-gui-duo/show-error-warn-info.png)

![image](https://javadecompiler.org/jd-gui-duo/warning.png)

## SpotBugs

Enable **Show SpotBugs warnings** in **Help → Preferences → Decompiler → Class file** to analyze opened class files in the background. The right-hand editor overview gutter shows bug icons distinct from compiler rectangles, colored red (ranks 1–4), orange (5–9), yellow (10–14) or blue (15–20). Hover over a bug icon to see its detailed warning description and rank; click it to navigate to the corresponding line. Multiple SpotBugs warnings on the same line share a bug icon with the most severe rank; a compiler rectangle is still shown beside it when present.

SpotBugs analyzes the original bytecode, not the decompiled Java text. Warnings without a known source line or corresponding decompiler line mapping are omitted. Analysis is limited to the opened class, with its local archive or class directory used for dependency resolution when available; missing dependencies can limit the results.

## Advanced class lookup

When this option is selected, the jars located in the same directory and the jmods (or rt.jar) of JAVA_HOME will be used by decompilers for better type resolution.
Currently, the decompilers supporting this are CFR, JD-Core v1, Procyon.
For optimal results, setup your JAVA_HOME to the same JDK that was used to build the jar you want to decompile (if any doubt, check the META-INF/MANIFEST.MF inside the jar).
The running JRE of jd-gui-duo does not interfere.
This option does not support jars in war.

## JRE System Library

This option applies to the Eclipse AST parser, which is used in various contexts to provide :
  - hyperlinks to navigate into source files (*.java)
  - indexing for search into source files (*.java)
  - compiler errors and warnings in decompiled sources (\*.class) and in sources (\*.java)

By default, it uses the running VM of jd-gui-duo, but you can choose another JRE system library by unticking "Include running VM boot classpath".
You can also choose a compatible Source and Compliance.

![image](https://javadecompiler.org/jd-gui-duo/eclipse-preferences-panel.png)

## Line number realignment

This is a known option from the original JD-GUI that enables to align code for debugging if the debugging information is present in the class files.
Switch it on with **Line Number Realignment**, below the engine list in the preferences. JD-Core v0 and v1 do it themselves; the output of the other engines is realigned by parsing it.
If the code is misaligned, the numbers will appear in red.

![image](https://javadecompiler.org/jd-gui-duo/realign.png)

![image](https://javadecompiler.org/jd-gui-duo/misaligned.png)

## Dockable panels

Open the Project Explorer / Debug thread panel with **Navigation > Show Explorer Panel** when an archive is selected, or the Variables / Breakpoints / Expressions panel with **Debug > Show Debug Panel**.
Drag either divider to resize its panel. Click the small triangle centered on the divider to collapse or expand the panel; the arrow points in the direction the panel will move.

**Side-by-side layout:** the debugger is stopped at a breakpoint, with the thread tree, decompiled source and live variables visible.

![Explorer and Debug panels docked on the left and right of the decompiled source](assets/screenshots/dockable-panels/docked.png)

Use **Dock...** to place either panel on the left, right, top or bottom, or detach it into a resizable floating window. The same choices are available under **Navigation > Dock Explorer Panel** and **Debug > Dock Debug Panel** if a narrow or short window clips the dock controls.

**Bottom docking:** the Variables panel can move below the source editor while the Explorer stays on the left.

![Debug panel docked along the bottom of the window](assets/screenshots/dockable-panels/bottom-docked.png)

**Collapsed panels:** hide both sidebars to give the source editor more room. Click the triangles at the edges to reopen them; their previous sizes are restored when space permits.

![Both side panels collapsed, with centered show triangles at the window edges](assets/screenshots/dockable-panels/collapsed.png)

**Floating window:** the detached Debug panel stays resizable and shares the debugger keyboard shortcuts with the main window.

![Live Debug variables in a separate floating window next to the source editor](assets/screenshots/dockable-panels/floating.png)

Closing a floating window docks the panel back at its previous edge. The docked position, horizontal and vertical sizes, and collapsed state are saved separately for each panel. A floating explorer follows its archive tab.

## Remove unnecessary casts

This option uses the same feature as Eclipse to cleanup unnecessary casts.

## Dark mode

![image](https://javadecompiler.org/jd-gui-duo/dark-mode.png)

## Quick outline

Quick outline (CTRL+SHIFT+O) is a feature which was present in the C++ versions 0.3.x of jd-gui and is now present in jd-gui-duo.
It now includes "filter as you type" feature.

![image](https://javadecompiler.org/jd-gui-duo/quick-outline.png)

### For memory, jd-gui 0.3.6 :

![image](https://javadecompiler.org/jd-gui-duo/quick-outline-old.png)

## Session restore

When JD-GUI-DUO starts without explicit input files, it can reopen the files remembered from the previous session.

## Single instance

On non-macOS platforms, there is also a single-instance preference for the main window. When enabled, opening files in a second launch forwards them to the already running window instead of creating another application instance.

# Credits

Decompiler|Author|Link|License
--- | --- | --- | ---
CFR|Lee Benfield|https://github.com/leibnitz27/cfr|MIT
Procyon|Mike Strobel|https://github.com/mstrobel/procyon|Apache v2
Fernflower|Jetbrains|https://github.com/JetBrains/intellij-community/tree/master/plugins/java-decompiler/engine|Apache v2
Vineflower|Vineflower|https://github.com/Vineflower/vineflower|Apache v2
JADX|Skylot|https://github.com/skylot/jadx|Apache v2
JD-GUI|Emmanuel Dupuy|https://github.com/java-decompiler/jd-gui|GPL v3

## Sponsors

<table>
  <tr>
    <td><img src="https://raw.githubusercontent.com/SignPath/docs-product/main/docs/assets/signpath-logo.svg" alt="SignPath logo" width="200"></td>
    <td>Free code signing on Windows provided by <a href="https://signpath.io/">SignPath.io</a>, certificate by <a href="https://signpath.org/">SignPath Foundation</a></td>
  </tr>
</table>
