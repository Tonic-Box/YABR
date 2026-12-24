package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.stmt.ReturnStmt;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for return statements.
 */
@FunctionalInterface
public interface ReturnHandler
{

    /**
     * Handle a return statement.
     * @param ctx       the editing context
     * @param returnStmt the return statement
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, ReturnStmt returnStmt);
}
