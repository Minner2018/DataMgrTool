package com.example.datamgrtool.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

public class DevToolLauncher {

    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(10);
    private static final int BACKEND_PORT = 8080;
    private static final int FRONTEND_PORT = 5173;

    private final Path projectRoot;
    private final List<Thread> logThreads = new CopyOnWriteArrayList<>();

    private Process backendProcess;
    private Process frontendProcess;
    private Process watchdogProcess;

    public DevToolLauncher(Path projectRoot) {
        this.projectRoot = projectRoot;
    }

    public static void main(String[] args) throws Exception {
        Path projectRoot = Path.of("").toAbsolutePath().normalize();
        DevToolLauncher launcher = new DevToolLauncher(projectRoot);
        launcher.start();
    }

    // 启动前后端并托管整个开发会话，任一子进程退出时会主动收掉另一侧。
    public void start() throws Exception {
        ensurePortAvailable(BACKEND_PORT, "backend");
        ensurePortAvailable(FRONTEND_PORT, "frontend");

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            stopProcess(frontendProcess, "frontend");
            stopProcess(backendProcess, "backend");
        }, "dev-tool-launcher-shutdown"));

        backendProcess = startBackend();
        log("launcher", "backend pid=" + backendProcess.pid());

        frontendProcess = startFrontend();
        log("launcher", "frontend pid=" + frontendProcess.pid());
        watchdogProcess = startWatchdog(ProcessHandle.current().pid(), backendProcess.pid(), frontendProcess.pid());
        log("launcher", "watchdog pid=" + watchdogProcess.pid());
        log("launcher", "press Ctrl+C to stop both processes");

        int exitedIndex = waitForExit();
        if (exitedIndex == 0) {
            log("launcher", "backend exited, stopping frontend");
            stopProcess(frontendProcess, "frontend");
        } else {
            log("launcher", "frontend exited, stopping backend");
            stopProcess(backendProcess, "backend");
        }
        stopProcess(watchdogProcess, "watchdog");
    }

    // 后端通过 Maven Wrapper 启动，并把本地仓库固定到项目目录下避免污染全局环境。
    private Process startBackend() throws IOException {
        List<String> command = new ArrayList<>();
        command.add("cmd.exe");
        command.add("/c");
        command.add("mvnw.cmd");
        command.add("spring-boot:run");

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(projectRoot.toFile());
        Map<String, String> env = builder.environment();
        env.putIfAbsent("MAVEN_USER_HOME", projectRoot.resolve(".m2").toString());

        Process process = builder.start();
        pipeLogs(process, "backend");
        return process;
    }

    private Process startFrontend() throws IOException {
        List<String> command = List.of("bun", "run", "dev", "--host", "0.0.0.0");
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(projectRoot.resolve("frontend").toFile());

        Process process = builder.start();
        pipeLogs(process, "frontend");
        return process;
    }

    // 看门狗进程在启动器自身异常退出后兜底清理前后端，避免残留孤儿进程。
    private Process startWatchdog(long launcherPid, long backendPid, long frontendPid) throws IOException {
        String script = "$launcher=" + launcherPid + "; $backend=" + backendPid + "; $frontend=" + frontendPid + "; "
                + "while (Get-Process -Id $launcher -ErrorAction SilentlyContinue) { Start-Sleep -Milliseconds 500 }; "
                + "taskkill /PID $backend /T /F *> $null; "
                + "taskkill /PID $frontend /T /F *> $null";

        ProcessBuilder builder = new ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-WindowStyle",
                "Hidden",
                "-Command",
                script
        );
        builder.directory(projectRoot.toFile());
        return builder.start();
    }

    private int waitForExit() throws InterruptedException {
        while (true) {
            if (backendProcess != null && !backendProcess.isAlive()) {
                return 0;
            }
            if (frontendProcess != null && !frontendProcess.isAlive()) {
                return 1;
            }
            Thread.sleep(500);
        }
    }

    private void pipeLogs(Process process, String name) {
        Thread stdoutThread = new Thread(() -> readStream(process, name, false), name + "-stdout");
        Thread stderrThread = new Thread(() -> readStream(process, name, true), name + "-stderr");
        stdoutThread.setDaemon(true);
        stderrThread.setDaemon(true);
        logThreads.add(stdoutThread);
        logThreads.add(stderrThread);
        stdoutThread.start();
        stderrThread.start();
    }

    private void readStream(Process process, String name, boolean errorStream) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                errorStream ? process.getErrorStream() : process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log(name, line);
            }
        } catch (IOException ex) {
            log("launcher", "failed to read " + name + " logs: " + ex.getMessage());
        }
    }

    // 优先温和停止进程，超时或中断时再升级到整棵进程树强杀。
    private void stopProcess(Process process, String name) {
        if (process == null) {
            return;
        }

        try {
            closeProcessStreams(process);
            if (process.isAlive()) {
                log("launcher", "stopping " + name + " pid=" + process.pid());
                process.destroy();
                if (!process.waitFor(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                    killProcessTree(process.pid(), name);
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            killProcessTree(process.pid(), name);
        } finally {
            waitForLogThreads();
        }
    }

    // Windows 下通过 taskkill /T 一次性杀掉子进程链，避免 dev server 残留。
    private void killProcessTree(long pid, String name) {
        try {
            log("launcher", "force killing " + name + " process tree pid=" + pid);
            Process taskkill = new ProcessBuilder(
                    "taskkill",
                    "/PID",
                    String.valueOf(pid),
                    "/T",
                    "/F"
            ).start();
            taskkill.waitFor(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log("launcher", "failed to kill " + name + " process tree: " + ex.getMessage());
        }
    }

    private void closeProcessStreams(Process process) {
        try {
            process.getInputStream().close();
        } catch (IOException ignored) {
        }
        try {
            process.getErrorStream().close();
        } catch (IOException ignored) {
        }
        try {
            process.getOutputStream().close();
        } catch (IOException ignored) {
        }
    }

    // 等待日志线程尽量消费完最后一批输出，避免进程退出时吞掉尾部日志。
    private void waitForLogThreads() {
        for (Thread thread : new ArrayList<>(logThreads)) {
            if (!thread.isAlive()) {
                logThreads.remove(thread);
                continue;
            }
            try {
                thread.join(500);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
            if (!thread.isAlive()) {
                logThreads.remove(thread);
            }
        }
    }

    private void ensurePortAvailable(int port, String serviceName) {
        try (ServerSocket ignored = new ServerSocket(port)) {
            // Port is available.
        } catch (IOException ex) {
            throw new IllegalStateException("cannot start " + serviceName + ": port " + port + " is already in use");
        }
    }

    private void log(String source, String message) {
        System.out.println("[" + source + "] " + message);
    }
}
