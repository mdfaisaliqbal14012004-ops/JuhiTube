package com.faisal.downkit;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class AboutDeveloperTest {

    @Test
    public void testDeveloperProfileInfo() {
        String name = "Mohammad Faisal Iqbal";
        String title = "AI & ML Engineer";
        String institution = "Indian Institute of Technology Jammu (IIT Jammu)";
        String role = "Founder & Developer of JuhiTube";

        assertNotNull(name);
        assertEquals("Mohammad Faisal Iqbal", name);
        assertEquals("AI & ML Engineer", title);
        assertEquals("Indian Institute of Technology Jammu (IIT Jammu)", institution);
        assertEquals("Founder & Developer of JuhiTube", role);
    }
}
