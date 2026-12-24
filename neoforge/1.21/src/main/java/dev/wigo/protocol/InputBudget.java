package dev.wigo.protocol;

/** Allows the backlog that follows a server pause, but not a sustained flood. */
public final class InputBudget {
    private final double perSecond,burst;private double left;private long last;
    public InputBudget(double perSecond,double burst){this(perSecond,burst,System.nanoTime());}
    InputBudget(double perSecond,double burst,long now){this.perSecond=perSecond;this.burst=burst;left=burst;last=now;}
    public boolean take(double cost){return take(cost,System.nanoTime());}
    boolean take(double cost,long now){refill(now);if(left<cost)return false;left-=cost;return true;}
    /** True once a flood is clearly over, so recovery messages stay rare too. */
    public boolean recovered(){return recovered(System.nanoTime());}
    boolean recovered(long now){refill(now);return left>=burst/2;}
    private void refill(long now){left=Math.min(burst,left+Math.max(0,now-last)/1e9*perSecond);last=now;}
}
