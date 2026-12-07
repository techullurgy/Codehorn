import type { BeforeMount } from "@monaco-editor/react";

/** Registers the CodeHorn editor themes: warm black / paper with the brand yellow for cursor, selection and highlights. */
export const defineCodehornThemes: BeforeMount = (monaco) => {
  monaco.editor.defineTheme("codehorn-dark", {
    base: "vs-dark",
    inherit: true,
    rules: [
      { token: "comment", foreground: "7d7d6b", fontStyle: "italic" },
      { token: "keyword", foreground: "f4e409" },
      { token: "string", foreground: "9be3a0" },
      { token: "number", foreground: "ffb86b" },
      { token: "type", foreground: "8fd0ff" },
    ],
    colors: {
      "editor.background": "#0b0b09",
      "editor.foreground": "#ececdf",
      "editorLineNumber.foreground": "#5c5c4b",
      "editorLineNumber.activeForeground": "#f4e409",
      "editorCursor.foreground": "#f4e409",
      "editor.selectionBackground": "#f4e40940",
      "editor.lineHighlightBackground": "#15150f",
      "editorIndentGuide.background1": "#22221a",
      "editorWidget.background": "#151510",
      "scrollbarSlider.background": "#2a2a2088",
    },
  });
  monaco.editor.defineTheme("codehorn-light", {
    base: "vs",
    inherit: true,
    rules: [
      { token: "comment", foreground: "8d8a72", fontStyle: "italic" },
      { token: "keyword", foreground: "7a6f00" },
      { token: "string", foreground: "2f7d3b" },
      { token: "number", foreground: "b45309" },
    ],
    colors: {
      "editor.background": "#ffffff",
      "editor.foreground": "#1c1b11",
      "editorLineNumber.foreground": "#a29e84",
      "editorLineNumber.activeForeground": "#14130a",
      "editorCursor.foreground": "#14130a",
      "editor.selectionBackground": "#f4e40966",
      "editor.lineHighlightBackground": "#fbfaf3",
    },
  });
};
