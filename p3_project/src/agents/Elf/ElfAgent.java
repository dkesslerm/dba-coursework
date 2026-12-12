package agents.Elf;

import jade.core.Agent;

public class ElfAgent extends Agent {
    /*
        The elf translator. It only talks through JADE messages,
        it never connects to DBA Lab.
    */

    @Override
    protected void setup() {
        System.out.println("Elf ready to translate");
        addBehaviour(new ElfBehaviour(this));
    }
}