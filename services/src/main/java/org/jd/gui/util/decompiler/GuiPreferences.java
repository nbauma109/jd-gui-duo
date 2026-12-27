/*
 * © 2008-2019 Emmanuel Dupuy
 * © 2021-2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.decompiler;

public final class GuiPreferences {

    public static final String MAXIMUM_DEPTH_KEY                 = "DirectoryIndexerPreferences.maximumDepth";
    public static final String FONT_SIZE_KEY                     = "ViewerPreferences.fontSize";
    public static final String FONT_FAMILY_KEY                   = "ViewerPreferences.fontFamily";
    public static final String TREE_NODE_FONT_SIZE_KEY           = "ViewerPreferences.treeNodeFontSize";
    public static final String SELECTED_WORD_HIGHLIGHT_ENABLED   = "ViewerPreferences.selectedWordHighlight.enabled";
    public static final String SELECTED_WORD_HIGHLIGHT_COLOR     = "ViewerPreferences.selectedWordHighlight.color";
    public static final String SEARCH_HIGHLIGHT_COLOR            = "ViewerPreferences.searchHighlight.color";
    public static final String SELECTION_HIGHLIGHT_COLOR         = "ViewerPreferences.selectionHighlight.color";
    public static final String DIFF_ALGORITHM_KEY                = "ViewerPreferences.diffAlgorithm";
    public static final String DEFAULT_DIFF_ALGORITHM            = "MYERS";
    public static final String DEFAULT_SELECTED_WORD_HIGHLIGHT_ENABLED = "true";
    public static final String DEFAULT_SELECTED_WORD_HIGHLIGHT_COLOR   = "0x66FF66";
    public static final String DEFAULT_SEARCH_HIGHLIGHT_COLOR          = "0xFFFF66";
    public static final String DEFAULT_SELECTION_HIGHLIGHT_COLOR       = "0xF49810";
    public static final String DIFF_ADDED_COLOR                  = "ViewerPreferences.diffAdded.color";
    public static final String DIFF_REMOVED_COLOR                = "ViewerPreferences.diffRemoved.color";
    public static final String DIFF_CHANGED_COLOR                = "ViewerPreferences.diffChanged.color";
    public static final String DIFF_ADDED_DARK_COLOR             = "ViewerPreferences.diffAddedDark.color";
    public static final String DIFF_REMOVED_DARK_COLOR           = "ViewerPreferences.diffRemovedDark.color";
    public static final String DIFF_CHANGED_DARK_COLOR           = "ViewerPreferences.diffChangedDark.color";
    public static final String DEFAULT_DIFF_ADDED_COLOR          = "0xE5F2E5";
    public static final String DEFAULT_DIFF_REMOVED_COLOR        = "0xFFE5E5";
    public static final String DEFAULT_DIFF_CHANGED_COLOR        = "0xE5F2FF";
    public static final String DEFAULT_DIFF_ADDED_DARK_COLOR     = "0x285028";
    public static final String DEFAULT_DIFF_REMOVED_DARK_COLOR   = "0x502828";
    public static final String DEFAULT_DIFF_CHANGED_DARK_COLOR   = "0x284664";
    public static final String ERROR_BACKGROUND_COLOR            = "JdGuiPreferences.errorBackgroundColor";
    public static final String DECOMPILE_ENGINE                  = "ClassFileDecompilerPreferences.decompileEngine";
    public static final String PATCH_METHODS                     = "ClassFileDecompilerPreferences.patchMethods";
    public static final String SHOW_SPOTBUGS = "ClassFileDecompilerPreferences.showSpotBugs";
    public static final String SHOW_COMPILER_ERRORS              = "ClassFileDecompilerPreferences.showCompilerErrors";
    public static final String SHOW_COMPILER_WARNINGS            = "ClassFileDecompilerPreferences.showCompilerWarnings";
    public static final String SHOW_COMPILER_INFO                = "ClassFileDecompilerPreferences.showCompilerInfo";
    public static final String ADVANCED_CLASS_LOOKUP             = "ClassFileDecompilerPreferences.advancedClassLookup";
    public static final String REMOVE_UNNECESSARY_CASTS          = "ClassFileDecompilerPreferences.removeUnnecessaryCasts";
    public static final String INCLUDE_RUNNING_VM_BOOT_CLASSPATH = "ClassFileDecompilerPreferences.includeRunningVMBootClasspath";
    public static final String JRE_SYSTEM_LIBRARY_PATH           = "ClassFileDecompilerPreferences.jreSystemLibraryPath";

    private GuiPreferences() {
    }
}
