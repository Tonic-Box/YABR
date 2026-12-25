package com.tonic.yabr.parser.constpool;

import com.tonic.yabr.parser.ClassFile;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Represents a CONSTANT_Long entry in the constant pool.
 */
public class LongItem extends Item<Long>
{
    private Long value;

    /**
     * Sets the constant this item holds.
     * @param value the long value
     */
    public void setValue(Long value)
    {
        this.value = value;
    }

    @Override
    public void read(ClassFile classFile)
    {
        this.value = classFile.readLong();
    }

    @Override
    public void write(DataOutputStream dos) throws IOException
    {
        dos.writeLong(value);
    }

    @Override
    public byte getType()
    {
        return ITEM_LONG;
    }

    @Override
    public Long getValue()
    {
        return value;
    }
}
