package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.NewExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for object instantiation expressions (new).
 */
@FunctionalInterface
public interface NewExprHandler
{

    /**
     * Handle a new expression.
     * @param ctx     the editing context
     * @param newExpr the new expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, NewExpr newExpr);
}
