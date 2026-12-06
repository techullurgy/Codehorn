package com.techullurgy.codehorn.code_execution.services

import com.techullurgy.codehorn.common.code.execution.services.templates.utils.CTemplates
import com.techullurgy.codehorn.common.code.execution.services.templates.utils.CppTemplates
import com.techullurgy.codehorn.common.code.execution.services.templates.utils.JavaTemplates
import com.techullurgy.codehorn.common.code.execution.services.templates.utils.JavascriptTemplates
import com.techullurgy.codehorn.common.code.execution.services.templates.utils.PythonTemplates
import com.techullurgy.codehorn.common.models.Language

/** The harness every file starts with: imports and the `MainUtils` helpers that read the testcase file. */
object LanguageTemplates {
    data class Pieces(val imports: String, val utils: String)

    fun of(language: Language): Pieces = when (language) {
        // The Python templates are written with a `|` margin that has to be stripped.
        Language.PYTHON -> Pieces(PythonTemplates.IMPORTS.trimMargin(), PythonTemplates.UTILS.trimMargin())
        Language.JAVASCRIPT -> Pieces(JavascriptTemplates.IMPORTS.trimIndent(), JavascriptTemplates.UTILS.trimIndent())
        Language.JAVA -> Pieces(JavaTemplates.IMPORTS, JavaTemplates.UTILS)
        Language.CPP -> Pieces(CppTemplates.IMPORTS, CppTemplates.UTILS)
        Language.C -> Pieces(CTemplates.IMPORTS, CTemplates.UTILS)
    }
}
