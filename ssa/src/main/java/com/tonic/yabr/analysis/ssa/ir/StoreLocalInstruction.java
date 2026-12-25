package com.tonic.yabr.analysis.ssa.ir;

import com.tonic.yabr.analysis.ssa.value.SSAValue;
import com.tonic.yabr.analysis.ssa.value.Value;
import com.tonic.yabr.analysis.ssa.visitor.IRVisitor;

import java.util.List;

/**
 * A store to a local variable slot, used during lifting before SSA conversion.
 */
public class StoreLocalInstruction extends IRInstruction
{

    private final int localIndex;
    private Value value;

    /**
     * Creates a local store and registers a use of an SSA value.
     * @param localIndex the local variable slot to write
     * @param value the value to store
     */
    public StoreLocalInstruction(int localIndex, Value value)
    {
        super();
        this.localIndex = localIndex;
        this.value = value;
        if (value instanceof SSAValue)
        {
            SSAValue ssa = (SSAValue) value;
            ssa.addUse(this);
        }
    }

    /**
     * @return the local index
     */
    public int getLocalIndex()
    {
        return localIndex;
    }

    /**
     * @return the value
     */
    public Value getValue()
    {
        return value;
    }

    @Override
    public List<Value> getOperands()
    {
        return List.of(value);
    }

    @Override
    public void replaceOperand(Value oldValue, Value newValue)
    {
        if (value.equals(oldValue))
        {
            if (value instanceof SSAValue)
            {
                SSAValue ssa = (SSAValue) value;
                ssa.removeUse(this);
            }
            value = newValue;
            if (newValue instanceof SSAValue)
            {
                SSAValue ssa = (SSAValue) newValue;
                ssa.addUse(this);
            }
        }
    }

    @Override
    public <T> T accept(IRVisitor<T> visitor)
    {
        return visitor.visitStoreLocal(this);
    }

    @Override
    public IRInstruction copyWithNewOperands(SSAValue newResult, List<Value> newOperands)
    {
        if (newOperands.isEmpty()) return null;
        return new StoreLocalInstruction(localIndex, newOperands.get(0));
    }

    @Override
    public String toString()
    {
        return "store_local " + localIndex + ", " + value;
    }
}
