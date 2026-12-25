package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;

import java.io.DataOutputStream;
import java.io.IOException;

import static com.tonic.yabr.util.Opcode.*;

/**
 * Represents the LLOAD instruction (0x16).
 */
public class LLoadInstruction extends Instruction implements LocalVarInstruction
{
    private final int varIndex;

    /**
     * Constructs an LLoadInstruction.
     * @param opcode   The opcode of the instruction.
     * @param offset   The bytecode offset of the instruction.
     * @param varIndex The index of the local variable to load.
     */
    public LLoadInstruction(int opcode, int offset, int varIndex)
    {
        super(opcode, offset, isShortForm(opcode) ? 1 : 2);
        this.varIndex = varIndex;
    }

    /**
     * @return the var index
     */
    public int getVarIndex()
    {
        return varIndex;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Determines if the opcode is a short-form LLOAD instruction.
     * @param opcode The opcode to check.
     * @return True if the opcode is LLOAD_0-3, false otherwise.
     */
    private static boolean isShortForm(int opcode)
    {
        return opcode >= LLOAD_0.getCode() && opcode <= LLOAD_3.getCode();
    }

    /**
     * Writes the LLOAD opcode and its operand to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
        if (!isShortForm(opcode))
        {
            dos.writeByte(varIndex);
        }
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (pushes a long, which occupies two stack slots).
     */
    @Override
    public int getStackChange()
    {
        return 2;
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
     * @return The mnemonic and variable index of the instruction.
     */
    @Override
    public String toString()
    {
        return String.format("LLOAD %d", varIndex);
    }
}
