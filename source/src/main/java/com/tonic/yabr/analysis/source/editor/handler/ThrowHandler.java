package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.stmt.ThrowStmt;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for throw statements.
 */
@FunctionalInterface
public interface ThrowHandler
{

    /**
     * Handle a throw statement.
     * @param ctx       the editing context
     * @param throwStmt the throw statement
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, ThrowStmt throwStmt);
}
