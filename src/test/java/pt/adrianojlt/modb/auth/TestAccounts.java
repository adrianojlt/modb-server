package pt.adrianojlt.modb.auth;

import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.UserRepository;

public final class TestAccounts {

    private TestAccounts() {
    }

    /** Opens the web area to an account that a test has registered. */
    public static void approve(UserRepository userRepository, String email) {
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();

        user.approve();
        userRepository.save(user);
    }
}
