package com.tonic.yabr.analysis.execution.debug;

import com.tonic.yabr.analysis.execution.frame.StackFrame;
import com.tonic.yabr.analysis.execution.heap.ObjectInstance;
import com.tonic.yabr.analysis.execution.state.ConcreteValue;
import com.tonic.yabr.analysis.instruction.Instruction;

/**
 * No-op base implementation of {@link InstructionInterceptor} whose callbacks all continue
 * execution.
 */
public abstract class AbstractInterceptor implements InstructionInterceptor
{

    @Override
    public InterceptorAction beforeInstruction(StackFrame frame, Instruction instruction)
    {
        return InterceptorAction.CONTINUE;
    }

    @Override
    public void afterInstruction(StackFrame frame, Instruction instruction)
    {
    }

    @Override
    public InterceptorAction onMethodEntry(StackFrame frame)
    {
        return InterceptorAction.CONTINUE;
    }

    @Override
    public void onMethodExit(StackFrame frame, ConcreteValue returnValue)
    {
    }

    @Override
    public InterceptorAction onException(StackFrame frame, ObjectInstance exception)
    {
        return InterceptorAction.CONTINUE;
    }
}
