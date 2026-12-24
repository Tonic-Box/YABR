package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents the JVM ICONST_M1, ICONST_0, ICONST_1, ICONST_2, ICONST_3, ICONST_4, and ICONST_5 instructions.
 */
public class IConstInstruction extends Instruction
{
    private final int value;

    /**
     * Constructs an IConstInstruction.
     * @param opcode The opcode of the instruction.
     * @param offset The bytecode offset of the instruction.
     * @param value  The integer constant value.
     */
    public IConstInstruction(int opcode, int offset, int value)
    {
        super(opcode, offset, 1);
        this.value = value;
    }

    /**
     * @return the value
     */
    public int getValue()
    {
        return value;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Writes the ICONST_* opcode to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (pushes an int).
     */
    @Override
    public int getStackChange()
    {
        return 1;
    }

    /**
     * Returns the change in local variables caused by this instruction.
     * @return The local variables size change (none).
     */
    @Override
    public int getLocalChange()
    {
        return 0;
    }

    /**
     * Returns a string representation of the instruction.
     * @return The mnemonic and value of the instruction.
     */
    @Override
    public String toString()
    {
        return String.format("ICONST_%d", value);
    }
}
