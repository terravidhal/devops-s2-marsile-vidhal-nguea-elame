package com.formation.devops;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class AppTest {

    @Test
    public void greetReturnsExpectedMessage() {
        App app = new App();
        assertEquals("Hello, Jenkins!", app.greet("Jenkins"));
    }

    @Test
    public void addSumsTwoIntegers() {
        App app = new App();
        assertEquals(6, app.add(2, 3));
    }
}
