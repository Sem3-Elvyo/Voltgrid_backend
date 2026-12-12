package voltgrid.cli;

import voltgrid.demo.GenericsDemo;
import voltgrid.demo.QueueDemo;
import voltgrid.demo.StringLab;
import voltgrid.demo.ThreadDemo;
import voltgrid.util.Input;

/** MEMBER 3 / 4 - small runnable demos of Java concepts, handy to show in the viva. */
public class DemoMenu {

    public static void run() {
        System.out.println("1) start() vs run(), join, interrupt   2) Race condition and synchronized");
        System.out.println("3) The six thread states               4) Producer-consumer queue (wait/notify)");
        System.out.println("5) Strings: pool, StringBuilder        6) Generics and wildcards");
        int c = Input.integer("> ", 1, 6);
        try {
            switch (c) {
                case 1: ThreadDemo.startVsRun(); break;
                case 2: ThreadDemo.raceCondition(); break;
                case 3: ThreadDemo.allStates(); break;
                case 4: QueueDemo.run(); break;
                case 5: StringLab.run(); break;
                default: GenericsDemo.run();
            }
        } catch (InterruptedException e) {
            System.out.println("Demo interrupted.");
        }
    }
}
