package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.InstanceOfExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for instanceof expressions.
 */
@FunctionalInterface
public interface InstanceOfHandler
{

    /**
     * Handle an instanceof expression.
     * @param ctx        the editing context
     * @param instanceOf the instanceof expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, InstanceOfExpr instanceOf);
}
