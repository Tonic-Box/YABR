package com.tonic.yabr.analysis.instruction;

import com.tonic.yabr.analysis.visitor.AbstractBytecodeVisitor;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.InterfaceRefItem;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.MethodRefItem;
import com.tonic.yabr.parser.constpool.NameAndTypeRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents the INVOKESPECIAL instruction (0xB7).
 */
public class InvokeSpecialInstruction extends Instruction implements InvokeInsn
{
    private final int methodIndex;
    private final ConstPool constPool;

    /**
     * Constructs an InvokeSpecialInstruction.
     * @param constPool  The constant pool associated with the class.
     * @param opcode     The opcode of the instruction.
     * @param offset     The bytecode offset of the instruction.
     * @param methodIndex The constant pool index for the method reference.
     */
    public InvokeSpecialInstruction(ConstPool constPool, int opcode, int offset, int methodIndex)
    {
        super(opcode, offset, 3); // opcode + two bytes method index
        if (opcode != 0xB7)
        {
            throw new IllegalArgumentException("Invalid opcode for InvokeSpecialInstruction: " + opcode);
        }
        this.methodIndex = methodIndex;
        this.constPool = constPool;
    }

    /**
     * @return the method index
     */
    public int getMethodIndex()
    {
        return methodIndex;
    }

    @Override
    public void accept(AbstractBytecodeVisitor visitor)
    {
        visitor.visit(this);
    }

    /**
     * Writes the INVOKESPECIAL opcode and its operand to the DataOutputStream.
     * @param dos The DataOutputStream to write to.
     * @throws IOException If an I/O error occurs.
     */
    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeByte(opcode);
        dos.writeShort(methodIndex);
    }

    /**
     * Returns the change in stack size caused by this instruction.
     * @return The stack size change (depends on method signature).
     */
    @Override
    public int getStackChange()
    {
        Item<?> item = constPool.getItem(methodIndex);
        int params, returnSlots;
        if (item instanceof MethodRefItem)
        {
            MethodRefItem method = (MethodRefItem) item;
            params = method.getParameterCount();
            returnSlots = method.getReturnTypeSlots();
        }
        else if (item instanceof InterfaceRefItem)
        {
            InterfaceRefItem iface = (InterfaceRefItem) item;
            params = iface.getParameterCount();
            returnSlots = iface.getReturnTypeSlots();
        }
        else
        {
            throw new IllegalStateException("Unexpected ref type: " + item.getClass());
        }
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
     * Resolves and returns a string representation of the method.
     * @return The method as a string.
     */
    public String resolveMethod()
    {
        Item<?> item = constPool.getItem(methodIndex);
        return item.toString();
    }

    /**
     * Returns the method name.
     * @return The method name.
     */
    public String getMethodName()
    {
        Item<?> item = constPool.getItem(methodIndex);
        int nameAndTypeIndex;
        if (item instanceof MethodRefItem)
        {
            nameAndTypeIndex = ((MethodRefItem) item).getValue().getNameAndTypeIndex();
        }
        else if (item instanceof InterfaceRefItem)
        {
            nameAndTypeIndex = ((InterfaceRefItem) item).getValue().getNameAndTypeIndex();
        }
        else
        {
            throw new IllegalStateException("Unexpected ref type: " + item.getClass());
        }
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(nameAndTypeIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getNameIndex());
        return utf8.getValue();
    }

    /**
     * Returns the class name that owns the method (with dots).
     * @return The owner class name.
     */
    public String getOwnerName()
    {
        return getOwnerClass().replace('/', '.');
    }

    /**
     * Returns the method descriptor.
     * @return The method descriptor.
     */
    public String getMethodDescriptor()
    {
        Item<?> item = constPool.getItem(methodIndex);
        int nameAndTypeIndex;
        if (item instanceof MethodRefItem)
        {
            nameAndTypeIndex = ((MethodRefItem) item).getValue().getNameAndTypeIndex();
        }
        else if (item instanceof InterfaceRefItem)
        {
            nameAndTypeIndex = ((InterfaceRefItem) item).getValue().getNameAndTypeIndex();
        }
        else
        {
            throw new IllegalStateException("Unexpected ref type: " + item.getClass());
        }
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(nameAndTypeIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getDescriptorIndex());
        return utf8.getValue();
    }

    /**
     * Returns the owner class internal name.
     * @return The owner class internal name.
     */
    public String getOwnerClass()
    {
        Item<?> item = constPool.getItem(methodIndex);
        int classIndex;
        if (item instanceof MethodRefItem)
        {
            classIndex = ((MethodRefItem) item).getValue().getClassIndex();
        }
        else if (item instanceof InterfaceRefItem)
        {
            classIndex = ((InterfaceRefItem) item).getValue().getClassIndex();
        }
        else
        {
            throw new IllegalStateException("Unexpected ref type: " + item.getClass());
        }
        ClassRefItem classRef = (ClassRefItem) constPool.getItem(classIndex);
        Utf8Item utf8 = (Utf8Item) constPool.getItem(classRef.getValue());
        return utf8.getValue();
    }

    /**
     * Returns a string representation of the instruction.
     * @return The mnemonic, method index, and resolved method.
     */
    @Override
    public String toString()
    {
        return String.format("INVOKESPECIAL #%d // %s", methodIndex, resolveMethod());
    }
}
