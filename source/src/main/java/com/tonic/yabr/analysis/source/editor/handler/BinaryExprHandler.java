package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.BinaryExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for binary expressions (arithmetic, comparison, logical operations).
 */
@FunctionalInterface
public interface BinaryExprHandler
{

    /**
     * Handle a binary expression.
     * @param ctx    the editing context
     * @param binary the binary expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, BinaryExpr binary);
}
