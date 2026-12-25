package com.tonic.yabr.analysis.execution.listener;

import com.tonic.yabr.analysis.execution.frame.StackFrame;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.parser.MethodEntry;

/**
 * Base listener that tracks the current method and a running instruction count for subclasses.
 */
public abstract class AbstractBytecodeListener implements BytecodeListener
{

    private MethodEntry currentMethod;
    private int instructionCount;

    @Override
    public void onFramePush(StackFrame frame)
    {
        this.currentMethod = frame.getMethod();
    }

    @Override
    public void afterInstruction(StackFrame frame, Instruction instruction)
    {
        instructionCount++;
    }

    protected MethodEntry getCurrentMethod()
    {
        return currentMethod;
    }

    protected int getInstructionCount()
    {
        return instructionCount;
    }

    /**
     * Clears the tracked current method and resets the instruction count to zero.
     */
    public void reset()
    {
        currentMethod = null;
        instructionCount = 0;
    }
}
