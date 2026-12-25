package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.ClassRefItem;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents the NEW instruction (0xBB).
 */
public class NewObjectInstruction extends Instruction
{
    private final int classIndex;
    private final ConstPool constPool;

    /**
     * Constructs a NewObjectInstruction.
     * @param constPool The constant pool associated with the class.
     * @param opcode    The opcode of the instruction.
     * @param offset    The bytecode offset of the instruction.
     * @param classIndex The constant pool index for the class reference.
     */
    public NewObjectInstruction(ConstPool constPool, int opcode, int offset, int classIndex)
    {
        super(opcode, offset, 3);
        if (opcode != 0xBB)
        {
            throw new IllegalArgumentException("Invalid opcode for NewObjectInstruction: " + opcode);
        }
        this.classIndex = classIndex;
        this.constPool = constPool;
    }

    /**
     * @return the constant pool index of the class reference
     */
    public int getClassIndex()
    {
        return classIndex;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Writes the NEW opcode and its operand to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
        dos.writeShort(classIndex);
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (pushes a reference).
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
     * Resolves and returns a string representation of the class.
     * @return The class as a string.
     */
    public String resolveClass()
    {
        ClassRefItem classRef = (ClassRefItem) constPool.getItem(classIndex);
        return classRef.getClassName();
    }

    /**
     * Returns a string representation of the instruction.
     * @return The mnemonic, class index, and resolved class.
     */
    @Override
    public String toString()
    {
        return String.format("NEW #%d // %s", classIndex, resolveClass());
    }
}
