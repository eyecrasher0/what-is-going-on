package dev.wigo.protocol;

/** Executable check for the message allowance. */
public final class InputBudgetTest {
    public static void run(){
        InputBudget budget=new InputBudget(40,200,0);
        for(int i=0;i<200;i++)check(budget.take(1,0),"A five second backlog is accepted");
        check(!budget.take(1,0)&&!budget.recovered(0),"A flood is stopped");
        check(budget.take(1,25_000_000L)&&!budget.take(1,25_000_000L),"The allowance returns with time");
        check(!budget.recovered(2_000_000_000L)&&budget.recovered(2_600_000_000L),"Recovery waits for half of the allowance");
        for(int second=10;second<70;second++)for(int i=0;i<20;i++)check(budget.take(1,second*1_000_000_000L),"Twenty messages a second never run out");
        check(!budget.take(201,100_000_000_000L),"The allowance is capped");
        System.out.println("WIGO input budget passed");
    }
    private static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);}
}
