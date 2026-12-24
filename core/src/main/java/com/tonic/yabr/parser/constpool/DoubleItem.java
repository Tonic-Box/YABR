package com.tonic.yabr.parser.constpool;

import com.tonic.yabr.parser.ClassFile;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * A CONSTANT_Double entry in the constant pool.
 */
public class DoubleItem extends Item<Double>
{

    private Double value;

    /**
     * Replaces the constant this entry holds.
     * @param value the new double value
     */
    public void setValue(Double value)
    {
        this.value = value;
    }

    @Override
    public void read(ClassFile classFile)
    {
        this.value = classFile.readDouble();
    }

    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeDouble(value);
    }

    @Override
    public byte getType()
    {
        return ITEM_DOUBLE;
    }

    @Override
    public Double getValue()
    {
        return value;
    }
}
