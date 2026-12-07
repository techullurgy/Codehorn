import { create } from "zustand"

/** Both are defined in libs/monaco-themes.ts */
export type EditorTheme = 'codehorn-dark' | 'codehorn-light'

type EditorStore = {
  theme: EditorTheme
} & EditorStoreActions

type EditorStoreActions = {
  setTheme: (theme: EditorTheme) => void
}

export const useEditorStore = create<EditorStore>((set) => (
  {
    theme: 'codehorn-dark',
    setTheme: (theme) => set({ theme })
  }
))
