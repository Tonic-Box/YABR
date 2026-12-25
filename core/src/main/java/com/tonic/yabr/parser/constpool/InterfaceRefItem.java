package com.tonic.yabr.parser.constpool;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.structure.InterfaceRef;

import java.io.DataOutputStream;
import java.io.IOException;

import static com.tonic.yabr.parser.constpool.structure.InvokeParameterUtil.*;

/**
 * Represents a CONSTANT_InterfaceMethodref entry in the constant pool.
 */
public class InterfaceRefItem extends Item<InterfaceRef>
{
    private ConstPool constPool;
    private InterfaceRef value;

    /**
     * @return the const pool
     */
    public ConstPool getConstPool()
    {
        return constPool;
    }

    /**
     * Binds the pool used to resolve this reference, needed when the item was not read from a class file.
     * @param constPool the owning constant pool
     */
    public void setConstPool(ConstPool constPool)
    {
        this.constPool = constPool;
    }

    /**
     * Overwrites the class and name-and-type index pair.
     * @param value the new reference
     */
    public void setValue(InterfaceRef value)
    {
        this.value = value;
    }

    @Override
    public void read(ClassFile classFile)
    {
        this.constPool = classFile.getConstPool();
        int classIndex = classFile.readUnsignedShort();
        int nameAndTypeIndex = classFile.readUnsignedShort();
        this.value = new InterfaceRef(classIndex, nameAndTypeIndex);
    }

    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeShort(value.getClassIndex());
        dos.writeShort(value.getNameAndTypeIndex());
    }

    @Override
    public byte getType()
    {
        return ITEM_INTERFACE_REF;
    }

    @Override
    public InterfaceRef getValue()
    {
        return value;
    }

    /**
     * Repoints this interface-method reference at a different owner class (constant-pool class index).
     * @param classIndex the new CONSTANT_Class index
     */
    public void setClassIndex(int classIndex)
    {
        value.setClassIndex(classIndex);
    }

    /**
     * Returns the number of parameters for the interface method.
     * @return The number of parameters.
     */
    public int getParameterCount()
    {
        if (constPool == null)
        {
            throw new IllegalStateException("ConstPool not set. Ensure read(ClassFile) has been called.");
        }

        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(value.getNameAndTypeIndex());
        if (nameAndType == null)
        {
            throw new IllegalStateException("Invalid NameAndType index: " + value.getNameAndTypeIndex());
        }

        String descriptor = nameAndType.getDescriptor();
        return parseDescriptorParameters(descriptor);
    }

    /**
     * Returns the number of slots for the return type.
     * @return The number of return type slots.
     */
    public int getReturnTypeSlots()
    {
        if (constPool == null)
        {
            throw new IllegalStateException("ConstPool not set. Ensure read(ClassFile) has been called.");
        }

        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(value.getNameAndTypeIndex());
        if (nameAndType == null)
        {
            throw new IllegalStateException("Invalid NameAndType index: " + value.getNameAndTypeIndex());
        }

        String descriptor = nameAndType.getDescriptor();
        String returnType = parseDescriptorReturnType(descriptor);
        return determineTypeSlots(returnType);
    }

    /**
     * Retrieves the owner interface internal name from the constant pool.
     * @return The owner interface internal name.
     */
    public String getOwner()
    {
        if (constPool == null)
            return null;
        ClassRefItem classRef = (ClassRefItem) constPool.getItem(value.getClassIndex());
        Utf8Item utf8 = (Utf8Item) constPool.getItem(classRef.getValue());
        return utf8.getValue();
    }

    /**
     * Retrieves the method name from the constant pool.
     * @return The method name.
     */
    public String getName()
    {
        if (constPool == null)
            return null;
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(value.getNameAndTypeIndex());
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getNameIndex());
        return utf8.getValue();
    }

    /**
     * Retrieves the method descriptor from the constant pool.
     * @return The method descriptor.
     */
    public String getDescriptor()
    {
        if (constPool == null)
            return null;
        NameAndTypeRefItem nameAndType = (NameAndTypeRefItem) constPool.getItem(value.getNameAndTypeIndex());
        Utf8Item utf8 = (Utf8Item) constPool.getItem(nameAndType.getValue().getDescriptorIndex());
        return utf8.getValue();
    }
}
