package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.NewArrayExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for array instantiation expressions.
 */
@FunctionalInterface
public interface NewArrayHandler
{

    /**
     * Handle a new array expression.
     * @param ctx      the editing context
     * @param newArray the new array expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, NewArrayExpr newArray);
}
