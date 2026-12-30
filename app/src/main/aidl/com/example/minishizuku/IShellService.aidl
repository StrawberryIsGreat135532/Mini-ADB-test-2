package com.example.minishizuku;

interface IShellService {
    // Execute arbitrary shell command with UID 2000 (shell)
    String exec(String command);

    // Returns current UID to verify privileges
    int getUid();

    // Kill the server process cleanly
    void destroy();
}
