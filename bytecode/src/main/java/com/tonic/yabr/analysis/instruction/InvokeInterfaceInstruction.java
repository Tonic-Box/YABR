package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.InterfaceRefItem;
import com.tonic.yabr.parser.constpool.NameAndTypeRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents the INVOKEINTERFACE instruction (0xB9).
 */
public class InvokeInterfaceInstruction extends Instruction implements InvokeInsn
{
    private final int methodIndex;
    private final int count;
    private final ConstPool constPool;

    /**
     * Constructs an InvokeInterfaceInstruction.
     * @param constPool  The constant pool associated with the class.
     * @param opcode     The opcode of the instruction.
     * @param offset     The bytecode offset of the instruction.
     * @param methodIndex The constant pool index for the interface method reference.
     * @param count      The number of arguments the method takes (including the object reference).
     */
    public InvokeInterfaceInstruction(ConstPool constPool, int opcode, int offset, int methodIndex, int count)
    {
        super(opcode, offset, 5); // opcode + two bytes method index + one byte count + one byte zero
        if (opcode != 0xB9)
        {
            throw new IllegalArgumentException("Invalid opcode for InvokeInterfaceInstruction: " + opcode);
        }
        this.methodIndex = methodIndex;
        this.count = count;
        this.constPool = constPool;
    }

    /**
     * @return the method index
     */
    public int getMethodIndex()
    {
        return methodIndex;
    }

    /**
     * @return the count
     */
    public int getCount()
    {
        return count;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Writes the INVOKEINTERFACE opcode and its operands to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
        dos.writeShort(methodIndex);
        dos.writeByte(count);
        dos.writeByte(0);
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (depends on method signature).
     */
    @Override
    public int getStackChange()
    {
        InterfaceRefItem method = (InterfaceRefItem) constPool.getItem(methodIndex);
        int params = method.getParameterCount();
        int returnSlots = method.getReturnTypeSlots();
        return -(params + 1) + returnSlots;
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
     * Resolves and returns a string representation of the interface method.
     * @return The interface method as a string.
     */
    public String resolveMethod()
    {
        InterfaceRefItem method = (InterfaceRefItem) constPool.getItem(methodIndex);
        return method.toString();
    }

    /**
     * Returns the method name.
     * @return The method name.
     */
    public String getMethodName()
    {
        InterfaceRefItem method = (InterfaceRefItem) constPool.getItem(methodIndex);
        int nameAndTypeIndex = method.getValue().getNameAndTypeIndex();
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(nameAndTypeIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getNameIndex());
        return utf8.getValue();
    }

    /**
     * Returns the method descriptor.
     * @return The method descriptor.
     */
    public String getMethodDescriptor()
    {
        InterfaceRefItem method = (InterfaceRefItem) constPool.getItem(methodIndex);
        int nameAndTypeIndex = method.getValue().getNameAndTypeIndex();
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(nameAndTypeIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getDescriptorIndex());
        return utf8.getValue();
    }

    /**
     * Returns the owner interface name.
     * @return The owner interface internal name.
     */
    public String getOwnerClass()
    {
        InterfaceRefItem method = (InterfaceRefItem) constPool.getItem(methodIndex);
        int classIndex = method.getValue().getClassIndex();
        ClassRefItem classRef = (ClassRefItem) constPool.getItem(classIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(classRef.getValue());
        return utf8.getValue();
    }

    /**
     * Returns a string representation of the instruction.
     * @return The mnemonic, method index, count, and resolved method.
     */
    @Override
    public String toString()
    {
        return String.format("INVOKEINTERFACE #%d %d // %s", methodIndex, count, resolveMethod());
    }
}
