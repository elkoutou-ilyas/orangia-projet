package com.orangia.controller.auth;

import com.orangia.util.DatabaseTaskRunner;
import org.junit.jupiter.api.Test;

import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthTaskSubmissionTest {

    @Test
    void clearsEverySecretWhenExecutorRejectsAuthenticationTask() {
        DatabaseTaskRunner runner = new DatabaseTaskRunner(command -> {
            throw new RejectedExecutionException("executor stopped");
        });
        char[] password = "password".toCharArray();
        char[] accessCode = "secret-code".toCharArray();

        assertThrows(RejectedExecutionException.class, () -> AuthTaskSubmission.submit(
                runner, () -> true, ignored -> {}, ignored -> {}, password, accessCode));

        assertArrayEquals(new char[password.length], password);
        assertArrayEquals(new char[accessCode.length], accessCode);
        runner.close();
    }
}
