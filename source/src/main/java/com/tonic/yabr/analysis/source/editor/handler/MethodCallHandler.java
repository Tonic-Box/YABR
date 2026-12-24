package com.tonic.yabr.analysis.source.editor.handler;

import com.tonic.yabr.analysis.source.ast.expr.MethodCallExpr;
import com.tonic.yabr.analysis.source.editor.EditorContext;
import com.tonic.yabr.analysis.source.editor.Replacement;

/**
 * Handler for method call expressions.
 */
@FunctionalInterface
public interface MethodCallHandler
{

    /**
     * Handle a method call expression.
     * @param ctx  the editing context
     * @param call the method call expression
     * @return the replacement action
     */
    Replacement handle(EditorContext ctx, MethodCallExpr call);
}
