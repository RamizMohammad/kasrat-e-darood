package in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.lang.reflect.Method;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.ApiService;

/** Addresses go to Firebase as their kind only: no invite code, no id. */
public class MonitorTest {

    @Test
    public void everyAddressIsAPlainPattern() {
        for (Method m : ApiService.class.getDeclaredMethods()) {
            if (m.isSynthetic()) continue;
            String p = Monitor.pattern(m.getAnnotations());
            assertFalse(m.getName(), p.isEmpty() || p.contains("{") || p.contains("}") || p.contains("?"));
        }
    }

    @Test
    public void signIn() throws Exception {
        Method login = ApiService.class.getMethod("login",
                in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto.EmailLoginRequest.class);
        assertEquals("api/v1/auth/login", Monitor.pattern(login.getAnnotations()));
    }
}
