package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.CastExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for cast expressions.
 */
@FunctionalInterface
public interface CastHandler
{

    /**
     * Handle a cast expression.
     * @param ctx  the editing context
     * @param cast the cast expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, CastExpr cast);
}
