package com.tonic.yabr.parser.attribute;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.attribute.table.LineNumberTableEntry;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The LineNumberTable attribute: a mapping from bytecode offsets to source line numbers.
 */
public class LineNumberTableAttribute extends Attribute
{
    private List<LineNumberTableEntry> lineNumberTable;

    /**
     * Creates the attribute shell for parsing, attached to a member.
     * @param name the attribute name
     * @param parent the member the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public LineNumberTableAttribute(String name, MemberEntry parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
    }

    /**
     * Creates the attribute shell for parsing, attached to a class.
     * @param name the attribute name
     * @param parent the class the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public LineNumberTableAttribute(String name, ClassFile parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
    }

    /**
     * @return the line number table
     */
    public List<LineNumberTableEntry> getLineNumberTable()
    {
        return lineNumberTable;
    }

    @Override
    public void read(ClassFile classFile, int length)
    {
        if (length < 2)
        {
            throw new IllegalArgumentException("LineNumberTable attribute length must be at least 2, found: " + length);
        }
        int lineNumberTableLength = classFile.readUnsignedShort();
        if (length != 2 + 4 * lineNumberTableLength)
        {
            throw new IllegalArgumentException("Invalid LineNumberTable attribute length. Expected: " + (2 + 4 * lineNumberTableLength) + ", Found: " + length);
        }
        this.lineNumberTable = new ArrayList<>(lineNumberTableLength);
        for (int i = 0; i < lineNumberTableLength; i++)
        {
            int startPc = classFile.readUnsignedShort();
            int lineNumber = classFile.readUnsignedShort();
            lineNumberTable.add(new LineNumberTableEntry(startPc, lineNumber));
        }
    }

    @Override
    protected void writeInfo(DataOutputStream dos) throws IOException
    {
        dos.writeShort(lineNumberTable.size());
        for (LineNumberTableEntry entry : lineNumberTable)
        {
            dos.writeShort(entry.getStartPc());
            dos.writeShort(entry.getLineNumber());
        }
    }

    @Override
    public void updateLength()
    {
        this.length = 2 + (lineNumberTable.size() * 4);
    }

    @Override
    public String toString()
    {
        StringBuilder sb = new StringBuilder("LineNumberTableAttribute{lineNumberTable=[");
        for (LineNumberTableEntry entry : lineNumberTable)
        {
            sb.append(entry).append(", ");
        }
        if (!lineNumberTable.isEmpty())
        {
            sb.setLength(sb.length() - 2);
        }
        sb.append("]}");
        return sb.toString();
    }
}
