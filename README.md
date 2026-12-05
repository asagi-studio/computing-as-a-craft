# Computing as a Craft (CaaC)

CaaC is a Minecraft Java Edition mod about building and operating computing systems that treat items as data. Application cards decide what a PC runs: the Simple Storage Card provides 54 slots of network-accessible item storage, and the DHCP Server Card leases addresses on a routed LAN.

## First network

Install a Simple Storage Card in a PC. Connect a Terminal Interface to the PC with LAN Cable. Open each device, select its connected face, and enter an IPv4 address. Auto IP needs a DHCP server, described below. Enter the PC port's address in the terminal's destination field, choose an application port, and select Connect. The PC has port 0. The High-Spec PC has ports 0, 1, and 2, each with its own card slot and independent 54-slot Simple Storage inventory. The terminal remembers the successful connection and opens storage on subsequent visits. Use Back to change destinations. Place the terminal on a wall, floor, or ceiling to orient its panel. The PC retains its inventory when the card is removed. Breaking the PC drops the card and stored items.

With a Wiring Wrench in hand, aim anywhere on a cable's block. Right-click the half facing an adjacent cable to toggle that link immediately. Click the same spot again to reconnect. At a junction, aim toward the edge leading to the desired branch.

## Router LANs

Connect a cable to a Simple Router face, choose that face in its settings, enter the network address and prefix length in their separate fields, and select Set. New interfaces default to prefix length 24. For `192.168.0.0/24`, the NIC owns `.1`, hosts use `.2` through `.254`, and `.255` is broadcast. Existing host settings are retained and must be reassigned if outside the new range.

A LAN with devices supports one router interface, which is its gateway; devices have no gateway setting of their own. Subnets on one router must be disjoint. Use Clear to release an interface. The router forwards terminal access between its directly connected, loaded LANs. Prefixes /0 through /30 support the reserved gateway and broadcast model. A cable network without a configured router retains its original local-only behavior. To cross more than one router, use Basic Routers.

## Basic Routers and static routes

The Basic Router is the next tier after the Simple Router. Its settings screen uses the same fields, but each face takes its own address and prefix length, such as `10.0.0.1` and `30`, and may use any address of the subnet except the network and broadcast addresses. Devices behind it still use `.2` and up, skipping the router's own address.

Routers meet on LANs without devices. Such a router-only LAN may hold several Basic Router faces of the same subnet. Simple Router faces, faces of another subnet, PCs, and terminals are refused there with the reason.

Routes on the settings screen opens the router's route table: its connected subnets, then its static routes with whether each next hop answers as a Basic Router. Enter a destination such as `192.168.1.0/24` and a next hop, then Add or Remove. Clicking a row fills the fields, and adding an existing destination replaces it. A router holds up to 32 routes, and `0.0.0.0/0` catches every destination no other route matches. The next hop must be another address on one of the router's subnets, and connected subnets need no route.

A router delivers to its connected subnets and sends anything else to the next hop of the longest matching route. A Simple Router delivers only to its connected LANs. The reply needs its own way back, so routes are required in both directions; otherwise the request fails and names the router where the reply stops. A path may pass at most 16 routers, and loops are reported. Interfaces and routes are saved in the router, and existing Simple Router settings load unchanged.

## DHCP

Install a DHCP Server Card in any card slot of a PC on a routed LAN and enter that PC's address by hand. Auto IP on another device on the same LAN then leases the first free host address of the router subnet, and a device that already holds a valid address keeps it. Auto IP is refused when the LAN has no DHCP server, when the server PC has no address on that LAN, when two DHCP servers share the LAN, when the LAN has no configured router interface, or when the server's address is outside the router subnet. DHCP does not cross the router, so each LAN that uses Auto IP needs its own server. Typed addresses remain available on every LAN, including LANs without a router.

A terminal opens whatever application runs on the destination port. On a DHCP port it lists every host address of the router subnet with a checkbox, marks the addresses in use and the server's own, and offers Select All to check or clear the whole list. The list scrolls, and rows are drawn from their index, so large subnets stay cheap. A new card leases every host. Unchecked addresses are no longer leased, while a device that already holds one keeps it until it requests Auto IP again. The selection is stored per application port in the PC and survives removing the card. Two DHCP cards in one PC count as two DHCP servers on the LAN.

## Diagnostics

Right-click a cable with the Network Tester to open a report about its LAN: problems first, then every attached device face with its address, position, and the applications on each port. The report flags duplicate addresses, more than one router interface on a LAN with devices, Simple Routers sharing a LAN with another router, router-only LANs whose faces disagree on the subnet, addresses that are not hosts of the router subnet, faces without an address, and DHCP problems decided the same way Auto IP decides them. Right-click a CaaC device to list its six faces with their addresses and a summary of each cabled LAN, and choose a face to open that LAN's report. A Basic Router face also lists the router's static routes and whether each next hop answers. A router-only LAN shows its subnet and how many routers meet there. Refresh takes a new snapshot. Holding the tester, the whole cable block is the click target, and devices do not open their own screens.

Ping on the terminal settings screen checks whether the destination address answers through the selected face, without an application port. Chat shows whether the reply came from the same LAN or which router addresses it passed, starting with the LAN's gateway, which device answered, and what each of its ports runs, or why nothing answered. Router interfaces answer ping, but a terminal cannot connect to them because they run no applications.

## Package layout

Under `src/main/java/com/asagistudio/caac`, place each block under its family and each application card under `item.application`. The initial families are `block.computer.pc`, `block.cable.lan`, and `block.terminal`.

Keep network calculations independent of Minecraft world and UI classes. `network.address` owns IPv4 values and subnet arithmetic. `network.topology` discovers ports on loaded cable networks. `network.routing` holds router interfaces and static route tables, decides which router faces may share a LAN, and finds the LAN that holds a destination along with the reply's way back. `network.service` describes which application runs on each application port and resolves a client's request to its host. `network.dhcp` decides leases and keeps each server's scope of leasable addresses without reading the world. `network.nic` validates typed addresses and requests DHCP leases for a NIC. `network.diagnostics` builds the tester's reports, finds LAN problems from observed facts, and answers ping. `network.payload` carries configuration requests between the game client and server. Menus and client screens live under `menu` and `client.screen`.

## Tests

Production and test classes share package names and live under `src/main/java` and `src/test/java`, respectively. For example, `network/address/Ipv4Subnet.java` has a matching `network/address/Ipv4SubnetTest.java`. JUnit runs unit tests. Minecraft GameTest runs the integration and acceptance scenarios using fixtures from `src/test/resources`. The distribution JAR contains production classes and resources only.

| Command | Coverage |
| --- | --- |
| `.\gradlew.bat test` | UT (JUnit) |
| `.\gradlew.bat runGameTestServer` | IT and AT |
| `.\gradlew.bat check` | All three layers |

## Development

Open this directory in IntelliJ IDEA as a Gradle project. Select JDK 25 for both the project SDK and the Gradle JVM, and use the included Gradle Wrapper.

Run these commands from PowerShell in the repository root.

| Command | Purpose |
| --- | --- |
| `.\gradlew.bat runClient` | Launch the development client. |
| `.\gradlew.bat runServer` | Launch the development dedicated server. |
| `.\gradlew.bat build` | Build the mod jar in `build/libs/`. |

The development server writes its logs and world files under `run/server/`. For local-only testing, create or update `run/server/server.properties` with `server-ip=127.0.0.1` before launching. Wait for the `Done` message, then enter `stop` in the server console to shut it down cleanly.

GitHub Actions runs the Gradle build with Temurin JDK 25 on pushes and pull requests.
