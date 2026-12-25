package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.stmt.IfStmt;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for if statements.
 */
@FunctionalInterface
public interface IfHandler
{

    /**
     * Handle an if statement.
     * @param ctx    the editing context
     * @param ifStmt the if statement
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, IfStmt ifStmt);
}
