package com.tonic.yabr.fixtures;

public class UninitThisRepro
{
    int x;

    public UninitThisRepro(boolean b)
    {
        super();
        if (b)
        {
        }
        this.x = 1;
    }
}
