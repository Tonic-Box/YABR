package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.BinaryExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for assignment expressions.
 */
@FunctionalInterface
public interface AssignmentHandler
{

    /**
     * Handle an assignment expression.
     * @param ctx        the editing context
     * @param assignment the assignment expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, BinaryExpr assignment);
}
