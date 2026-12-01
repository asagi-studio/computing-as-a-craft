# Computing as a Craft (CaaC)

CaaC is a Minecraft Java Edition mod about building and operating computing systems that treat items as data. The project starts with the development environment for Minecraft 26.1.2, NeoForge, ModDevGradle, and JDK 25.

## Development

Open this directory in IntelliJ IDEA as a Gradle project. Select JDK 25 for both the project SDK and the Gradle JVM, and use the included Gradle Wrapper.

Run these commands from PowerShell in the repository root.

| Command | Purpose |
| --- | --- |
| `.gradlew.bat runClient` | Launch the development client. |
| `.gradlew.bat runServer` | Launch the development dedicated server. |
| `.gradlew.bat build` | Build the mod jar in `build/libs/`. |

The development server writes its logs and world files under `run/server/`. For local-only testing, create or update `run/server/server.properties` with `server-ip=127.0.0.1` before launching. Wait for the `Done` message, then enter `stop` in the server console to shut it down cleanly.

GitHub Actions runs the Gradle build with Temurin JDK 25 on pushes and pull requests.
