package com.tonic.yabr.parser.attribute;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.attribute.table.BootstrapMethod;
import com.tonic.yabr.util.Logger;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The BootstrapMethods attribute: bootstrap method entries for invokedynamic call sites.
 */
public class BootstrapMethodsAttribute extends Attribute
{
    private List<BootstrapMethod> bootstrapMethods;

    /**
     * Creates the attribute shell for parsing, attached to a member.
     * @param name the attribute name
     * @param parent the member the attribute belongs to
     * @param nameIndex constant-pool index of the name Utf8
     * @param length the attribute length in bytes
     */
    public BootstrapMethodsAttribute(String name, MemberEntry parent, int nameIndex, int length)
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
    public BootstrapMethodsAttribute(String name, ClassFile parent, int nameIndex, int length)
    {
        super(name, parent, nameIndex, length);
    }

    /**
     * Constructor for programmatic creation of a BootstrapMethods attribute.
     * @param constPool The constant pool to use for creating the attribute name.
     */
    public BootstrapMethodsAttribute(ConstPool constPool)
    {
        super("BootstrapMethods", (ClassFile) null, constPool.findOrAddUtf8("BootstrapMethods").getIndex(constPool), 2);
        this.bootstrapMethods = new ArrayList<>();
    }

    /**
     * @return the bootstrap methods
     */
    public List<BootstrapMethod> getBootstrapMethods()
    {
        return bootstrapMethods;
    }

    /**
     * Adds a bootstrap method entry.
     * @param methodHandleIndex The constant pool index of the method handle.
     * @param arguments The list of constant pool indices for the bootstrap arguments.
     */
    public void addBootstrapMethod(int methodHandleIndex, List<Integer> arguments)
    {
        if (bootstrapMethods == null)
        {
            bootstrapMethods = new ArrayList<>();
        }
        bootstrapMethods.add(new BootstrapMethod(methodHandleIndex, arguments));
    }

    @Override
    public void read(ClassFile classFile, int length)
    {
        int startIndex = classFile.getIndex();

        if (length < 2)
        {
            throw new IllegalArgumentException("BootstrapMethods attribute length must be at least 2, found: " + length);
        }

        int numBootstrapMethods = classFile.readUnsignedShort();
        this.bootstrapMethods = new ArrayList<>(numBootstrapMethods);
        for (int i = 0; i < numBootstrapMethods; i++)
        {
            if (classFile.getLength() - classFile.getIndex() < 4)
            {
                throw new IllegalArgumentException("Not enough bytes to read BootstrapMethod " + (i + 1));
            }
            int bootstrapMethodRef = classFile.readUnsignedShort();
            int numBootstrapArguments = classFile.readUnsignedShort();
            List<Integer> bootstrapArguments = new ArrayList<>(numBootstrapArguments);
            for (int j = 0; j < numBootstrapArguments; j++)
            {
                if (classFile.getLength() - classFile.getIndex() < 2)
                {
                    throw new IllegalArgumentException("Not enough bytes to read bootstrap argument " + (j + 1) + " of BootstrapMethod " + (i + 1));
                }
                bootstrapArguments.add(classFile.readUnsignedShort());
            }
            bootstrapMethods.add(new BootstrapMethod(bootstrapMethodRef, bootstrapArguments));
        }

        int bytesRead = classFile.getIndex() - startIndex;

        if (bytesRead != length)
        {
            Logger.error("Warning: BootstrapMethodsAttribute read mismatch. Expected: " + length + ", Read: " + bytesRead);
        }
    }

    @Override
    protected void writeInfo(DataOutputStream dos) throws IOException
    {
        dos.writeShort(bootstrapMethods.size());
        for (BootstrapMethod bm : bootstrapMethods)
        {
            dos.writeShort(bm.getBootstrapMethodRef());
            dos.writeShort(bm.getBootstrapArguments().size());
            for (Integer arg : bm.getBootstrapArguments())
            {
                dos.writeShort(arg);
            }
        }
    }

    @Override
    public void updateLength()
    {
        int size = 2;
        for (BootstrapMethod bm : bootstrapMethods)
        {
            size += 4;
            size += 2 * bm.getBootstrapArguments().size();
        }
        this.length = size;
    }

    @Override
    public String toString()
    {
        return "BootstrapMethodsAttribute{bootstrapMethods=" + bootstrapMethods + "}";
    }
}
