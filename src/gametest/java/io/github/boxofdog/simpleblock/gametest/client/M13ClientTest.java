package io.github.boxofdog.simpleblock.gametest.client;

import static io.github.boxofdog.simpleblock.gametest.client.CableClientTest.assertTrue;
import static io.github.boxofdog.simpleblock.gametest.client.CableClientTest.lookAtPoint;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import io.github.boxofdog.simpleblock.client.InventoryScreenAddons;
import io.github.boxofdog.simpleblock.client.mixin.AbstractContainerScreenAccessor;
import io.github.boxofdog.simpleblock.gametest.SimpleBlockTestLog;

/**
 * M13 in a real client ({@code m13-*} screenshots). In singleplayer and over a dedicated server:
 * the Shift + right-button glide across a chest's slots with real mouse input. One glide quick-moves each
 * occupied slot it crosses, once (gliding back changes nothing); gaps are harmless; the heavy-load cap and
 * the Overalls row still decide where things may go; letting go of Shift stops the glide; a plain right-drag
 * and a one-off Shift + right-click still do what vanilla does.
 */
public class M13ClientTest implements FabricClientGameTest {
	private static final int X = 110;
	private static final int Z = 20;
	/** Where the Trail Blazer benchmark's markers go (BUG-016). */
	private static final int TRAIL_X = 200;
	/** Where the M13 Blast Furnace and Ore Skip go (BUG-011/012/015/022). */
	private static final int FURNACE_X = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			BlockPos chest = yard(server);
			world.getConnection().waitForChunksRender();
			context.waitTicks(10);
			glide(context, server, chest, "m13");
			loadBar(context, server, chest, "m13");
			sortButton(context, server, chest, "m13");
			oldPro(context, server, chest);
			ropeScene(context, server, chest);
			furnaceScene(context, server, "m13");
			trailBlazerBenchmark(context, server, "m13");
			cargoScreen(context, server, chest);
		}
		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
			TestDedicatedServerConnection connection = server.connect()) {
			BlockPos chest = yard(server);
			connection.waitForChunksRender();
			context.waitTicks(10);
			glide(context, server, chest, "m13-server");
		}
	}

	private static BlockPos yard(TestServerContext server) {
		int g = server.computeOnServer(s -> {
			s.overworld().getChunk(X >> 4, Z >> 4);
			return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z);
		});
		server.runCommand("gamerule minecraft:advance_time false");
		server.runCommand("gamerule minecraft:spawn_monsters false");
		server.runCommand("time set noon");
		server.runCommand("fill " + (X - 4) + " " + (g - 1) + " " + (Z - 4) + " " + (X + 4) + " " + (g - 1) + " " + (Z + 4) + " minecraft:stone");
		server.runCommand("fill " + (X - 4) + " " + g + " " + (Z - 4) + " " + (X + 4) + " " + (g + 4) + " " + (Z + 4) + " minecraft:air");
		server.runCommand("gamemode survival @a");
		server.runCommand("tp @a " + (X + 0.5) + " " + g + " " + (Z + 0.5) + " 180 30");
		BlockPos chest = new BlockPos(X, g, Z - 2);
		server.runCommand("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " minecraft:chest[facing=south]");
		return chest;
	}

	private static void glide(ClientGameTestContext context, TestServerContext server, BlockPos chest, String shots) {
		List<String> log = new ArrayList<>();
		String c = chest.getX() + " " + chest.getY() + " " + chest.getZ();

		// 1. One glide over chest slots 0-4 (slot 3 empty), then back again: four stacks move, each once.
		server.runCommand("clear @a");
		server.runCommand("data merge block " + c + " {Items:[]}");
		server.runCommand("item replace block " + c + " container.0 with minecraft:cobblestone 20");
		server.runCommand("item replace block " + c + " container.1 with minecraft:iron_pickaxe");
		server.runCommand("item replace block " + c + " container.2 with minecraft:dirt 5");
		server.runCommand("item replace block " + c + " container.4 with minecraft:cobblestone 10");
		open(context, chest);
		InventoryScreenAddons.glideMoves = 0;
		context.getInput().holdShift();
		sweep(context, new int[] {0, 1, 2, 3, 4, 3, 2, 1, 0}, () -> context.takeScreenshot(shots + "-glide-midway"), 4);
		context.getInput().releaseShift();
		context.waitTicks(5);
		String chestAfter = contents(server, chest, 0, 5);
		String hotbar = playerContents(server, 0, 4);
		int moves = InventoryScreenAddons.glideMoves;
		log.add("glide: chest " + chestAfter + " | hotbar " + hotbar + " | glide moves " + moves);
		assertTrue(chestAfter.equals("-,-,-,-,-"), "the glide should empty chest slots 0-4: " + chestAfter);
		assertTrue(hotbar.equals("30 cobblestone,1 iron_pickaxe,5 dirt,-"), "hotbar-first, merged: " + hotbar);
		assertTrue(moves == 3, "slots 1, 2 and 4 by the glide (slot 0 by vanilla's own click), none twice: " + moves);
		close(context);

		// 2. The heavy-load cap: two 64-ingot stacks; the first fills the load, the second is refused and stays.
		server.runCommand("clear @a");
		server.runCommand("item replace block " + c + " container.0 with minecraft:iron_ingot 64");
		server.runCommand("item replace block " + c + " container.1 with minecraft:iron_ingot 64");
		open(context, chest);
		InventoryScreenAddons.glideMoves = 0;
		context.getInput().holdShift();
		// Back and forth: the refused stack is still there each time, but is tried once.
		sweep(context, new int[] {0, 1, 0, 1, 0}, null, -1);
		context.getInput().releaseShift();
		context.waitTicks(5);
		String capped = contents(server, chest, 0, 2);
		int tries = InventoryScreenAddons.glideMoves;
		log.add("cap: chest " + capped + ", refused slot tried " + tries + "x");
		assertTrue(capped.equals("-,64 iron_ingot"), "the second stack is over the heavy-load cap: " + capped);
		assertTrue(tries == 1, "a slot acts once per glide, even when its stack stays: " + tries);
		close(context);

		// 3. The Overalls row: a full inventory without the Overalls refuses; with them, the stack lands in row 9-17.
		server.runCommand("clear @a");
		server.runCommand("data merge block " + c + " {Items:[]}");
		server.runCommand("item replace block " + c + " container.0 with minecraft:cobblestone 7");
		for (int i = 0; i < 36; i++) {
			if (i < 9 || i >= 18) {
				server.runCommand("item replace entity @a container." + i + " with minecraft:stick 64");
			}
		}
		open(context, chest);
		context.getInput().holdShift();
		sweep(context, new int[] {0, 1}, null, -1);
		context.getInput().releaseShift();
		context.waitTicks(5);
		String full = contents(server, chest, 0, 1);
		close(context);
		server.runCommand("item replace entity @a armor.chest with simple_block:overalls");
		context.waitTicks(3);
		open(context, chest);
		context.getInput().holdShift();
		sweep(context, new int[] {1, 0}, null, -1);
		context.getInput().releaseShift();
		context.waitTicks(5);
		String row = playerContents(server, 9, 18);
		String left = contents(server, chest, 0, 1);
		log.add("overalls: without " + full + ", with: chest " + left + ", row 9-17 " + row);
		assertTrue(full.equals("7 cobblestone"), "no room without the Overalls row: " + full);
		assertTrue(left.equals("-") && row.contains("7 cobblestone"), "the Overalls row takes it: chest " + left + ", row " + row);
		close(context);

		// 4. Letting go of Shift mid-glide stops it; a plain right-drag moves nothing; one Shift + right-click moves one stack.
		server.runCommand("clear @a");
		server.runCommand("data merge block " + c + " {Items:[]}");
		for (int i = 0; i < 4; i++) {
			server.runCommand("item replace block " + c + " container." + i + " with minecraft:dirt " + (i + 1));
		}
		open(context, chest);
		context.getInput().holdShift();
		// Shift goes up once the glide reaches slot 1; the button stays down over slot 2.
		sweep(context, new int[] {0, 1, 2}, () -> context.getInput().releaseShift(), 1);
		context.waitTicks(5);
		String stopped = contents(server, chest, 0, 4);
		// A plain right-drag from the (now empty) slot 0 over 2 and 3, with an empty cursor.
		sweep(context, new int[] {0, 2, 3}, null, -1);
		context.waitTicks(5);
		String plain = contents(server, chest, 0, 4);
		context.getInput().holdShift();
		click(context, 2);
		context.getInput().releaseShift();
		context.waitTicks(5);
		String single = contents(server, chest, 0, 4);
		ItemStack carried = context.computeOnClient(client -> client.player.containerMenu.getCarried().copy());
		log.add("Shift up mid-glide " + stopped + "; plain right-drag " + plain + "; one Shift + right-click " + single + ", cursor " + describe(carried));
		assertTrue(stopped.equals("-,-,3 dirt,4 dirt"), "Shift released over slot 1: slot 2 stays: " + stopped);
		assertTrue(plain.equals(stopped), "a plain right-drag with an empty cursor moves nothing: " + plain);
		assertTrue(single.equals("-,-,-,4 dirt") && carried.isEmpty(), "one Shift + right-click moves one stack: " + single);
		close(context);
		server.runCommand("clear @a");
		server.runCommand("data merge block " + c + " {Items:[]}");

		SimpleBlockTestLog.info("CLIENT M13 GLIDE ({}): {}", shots, log);
	}

	/**
	 * BUG-010: the load bar stays on screen and clear of every slot, with and without the Overalls' backpack
	 * row, in the inventory, a chest and a double chest, at GUI scales 2 and 3 (at 1280 x 720, scale 3 leaves
	 * a double chest no room under its panel, so the bar takes the inventory label's row).
	 */
	private static void loadBar(ClientGameTestContext context, TestServerContext server, BlockPos chest, String shots) {
		BlockPos double0 = chest.east(2);
		server.runCommand("setblock " + double0.getX() + " " + double0.getY() + " " + double0.getZ() + " minecraft:chest[facing=south,type=right]");
		server.runCommand("setblock " + (double0.getX() + 1) + " " + double0.getY() + " " + double0.getZ() + " minecraft:chest[facing=south,type=left]");
		List<String> log = new ArrayList<>();
		int scaleBefore = context.computeOnClient(client -> client.options.guiScale().get());
		for (boolean overalls : new boolean[] {false, true}) {
			server.runCommand("clear @a");
			if (overalls) {
				server.runCommand("item replace entity @a armor.chest with simple_block:overalls");
			}
			server.runCommand("item replace entity @a container.20 with minecraft:iron_ingot 40");
			server.runCommand("item replace entity @a container.21 with minecraft:copper_ingot 30");
			context.waitTicks(5);
			for (int scale : new int[] {2, 3}) {
				context.runOnClient(client -> {
					client.options.guiScale().set(scale);
					client.resizeGui();
				});
				context.waitTicks(2);
				String tag = (overalls ? "overalls" : "plain") + "-scale" + scale;
				context.getInput().pressKey(options -> options.keyInventory);
				context.waitForScreen(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
				context.waitTicks(3);
				log.add(barCheck(context, "inventory " + tag));
				close(context);
				open(context, chest);
				log.add(barCheck(context, "chest " + tag));
				close(context);
				open(context, double0);
				int slots = context.computeOnClient(client -> ((AbstractContainerScreen<?>) client.gui.screen()).getMenu().slots.size());
				assertTrue(slots == 54 + 36, "a double chest: " + slots);
				log.add(barCheck(context, "double chest " + tag));
				if (overalls) {
					context.takeScreenshot(shots + "-double-chest-" + tag);
				}
				close(context);
			}
		}
		context.runOnClient(client -> {
			client.options.guiScale().set(scaleBefore);
			client.resizeGui();
		});
		server.runCommand("clear @a");
		SimpleBlockTestLog.info("CLIENT M13 BUG-010 LOAD BAR ({}): {}", shots, log);
	}

	/**
	 * BUG-017: Old Pro's offhand pickaxe, with the real attack key held on stone and a sword in the main hand.
	 * Without the full outfit (Headlamp, Overalls, Mining Boots) the sword is what mines: 30 ticks leave
	 * the stone standing. With it, the offhand iron pickaxe mines: the stone breaks in those 30 ticks,
	 * drops cobblestone, and the pickaxe (not the sword) wears.
	 */
	private static void oldPro(ClientGameTestContext context, TestServerContext server, BlockPos chest) {
		BlockPos stone = chest.west(2).above();
		String at = stone.getX() + " " + stone.getY() + " " + stone.getZ();
		List<String> log = new ArrayList<>();
		for (boolean outfit : new boolean[] {false, true}) {
			server.runCommand("clear @a");
			server.runCommand("kill @e[type=item]");
			server.runCommand("setblock " + at + " minecraft:stone");
			server.runCommand("item replace entity @a weapon.mainhand with minecraft:iron_sword");
			server.runCommand("item replace entity @a weapon.offhand with minecraft:iron_pickaxe");
			if (outfit) {
				server.runCommand("item replace entity @a armor.head with simple_block:headlamp");
				server.runCommand("item replace entity @a armor.chest with simple_block:overalls");
				server.runCommand("item replace entity @a armor.feet with simple_block:mining_boots");
			}
			context.waitTicks(5);
			lookAtPoint(context, Vec3.atCenterOf(stone));
			context.getInput().holdKeyFor(options -> options.keyAttack, 30);
			context.waitTicks(5);
			String[] result = server.computeOnServer(s -> {
				ServerPlayer player = s.overworld().players().getFirst();
				int cobble = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(stone).inflate(3),
					item -> item.getItem().is(net.minecraft.world.item.Items.COBBLESTONE)).size()
					// It may already have been picked up.
					+ player.getInventory().countItem(net.minecraft.world.item.Items.COBBLESTONE);
				return new String[] {String.valueOf(s.overworld().getBlockState(stone).isAir()), String.valueOf(cobble),
					String.valueOf(player.getOffhandItem().getDamageValue()), String.valueOf(player.getMainHandItem().getDamageValue()),
					io.github.boxofdog.simpleblock.workwear.Workwear.bonus(player).toString()};
			});
			log.add((outfit ? "outfit (" : "no outfit (") + result[4] + "): stone broken " + result[0] + ", cobblestone dropped (on the ground or picked up) " + result[1]
				+ ", pickaxe damage " + result[2] + ", sword damage " + result[3]);
			if (outfit) {
				assertTrue(result[0].equals("true") && result[1].equals("1") && result[2].equals("1") && result[3].equals("0"),
					"Old Pro mines with the offhand pickaxe: " + log);
			} else {
				assertTrue(result[0].equals("false") && result[2].equals("0"), "without the outfit the sword mines (slowly): " + log);
			}
		}
		server.runCommand("clear @a");
		server.runCommand("kill @e[type=item]");
		server.runCommand("setblock " + at + " minecraft:air");
		SimpleBlockTestLog.info("CLIENT M13 BUG-017 OLD PRO (attack held 30 ticks on stone, iron sword in hand, iron pickaxe in the offhand): {}", log);
	}

	/**
	 * BUG-015 and BUG-022: the Blast Furnace (placed with a real use-key press) and an Ore Skip, seen at grazing
	 * angles where flush, coplanar faces would flicker: the furnace front (posts and cornice, door frames, the
	 * tap), the output mold's clamps, the skip's corner posts and rims. Screenshots for the owner's retest.
	 */
	private static void furnaceScene(ClientGameTestContext context, TestServerContext server, String shots) {
		int g = server.computeOnServer(s -> {
			s.overworld().getChunk(FURNACE_X >> 4, 0);
			return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, FURNACE_X, 8);
		});
		server.runCommand("fill " + (FURNACE_X - 10) + " " + (g - 1) + " -4 " + (FURNACE_X + 10) + " " + (g - 1) + " 16 minecraft:stone");
		server.runCommand("fill " + (FURNACE_X - 10) + " " + g + " -4 " + (FURNACE_X + 10) + " " + (g + 8) + " 16 minecraft:air");
		server.runCommand("clear @a");
		server.runCommand("tp @a " + (FURNACE_X + 0.5) + " " + g + " 3.5 0 20");
		context.waitTicks(10);
		BlockPos front = new BlockPos(FURNACE_X, g, 8);
		server.runCommand("item replace entity @a weapon.mainhand with simple_block:blast_furnace");
		context.waitTicks(3);
		lookAtPoint(context, new Vec3(front.getX() + 0.5, front.getY() - 0.02, front.getZ() - 1.5));
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		server.runCommand("clear @a");
		server.runOnServer(s -> {
			var skip = io.github.boxofdog.simpleblock.skip.SkipContent.ORE_SKIP.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
			skip.snapTo(FURNACE_X + 7.5, g, 0.5, 0.0F, 0.0F);
			s.overworld().addFreshEntity(skip);
		});
		Object[][] views = {
			{"furnace-front", new Vec3(FURNACE_X - 6.5, g + 3.5, -1.5), new Vec3(FURNACE_X + 0.5, g + 2.2, 7.5)},
			{"furnace-front-far", new Vec3(FURNACE_X + 9.5, g + 5.0, -3.5), new Vec3(FURNACE_X + 0.5, g + 2.7, 7.5)},
			{"mold", new Vec3(FURNACE_X + 3.5, g + 1.5, 4.5), new Vec3(FURNACE_X + 0.5, g + 0.3, 6.5)},
			{"skip", new Vec3(FURNACE_X + 4.5, g + 4.5, -2.5), new Vec3(FURNACE_X + 8.0, g + 2.5, 1.0)},
			{"skip-far", new Vec3(FURNACE_X - 2.5, g + 6.0, -3.5), new Vec3(FURNACE_X + 8.0, g + 2.5, 1.0)},
		};
		for (Object[] view : views) {
			Vec3 eye = (Vec3) view[1];
			server.runCommand("tp @a " + eye.x + " " + (eye.y - 1.62) + " " + eye.z);
			context.waitTicks(5);
			lookAtPoint(context, (Vec3) view[2]);
			context.waitTicks(3);
			context.takeScreenshot(shots + "-zfight-" + view[0]);
		}
		server.runCommand("kill @e[type=simple_block:ore_skip]");
		casting(context, server, front, shots);
		server.runCommand("tp @a " + (X + 0.5) + " " + g + " " + (Z + 0.5) + " 180 30");
	}

	/**
	 * BUG-014: an empty-hand use on a freight cart (a minecart holding 100 raw iron) opens the read-only cargo
	 * window showing the cart's real contents, with no slot to take from or put in.
	 */
	private static void cargoScreen(ClientGameTestContext context, TestServerContext server, BlockPos chest) {
		Vec3 at = new Vec3(chest.getX() - 2.5, chest.getY(), chest.getZ() + 2.5);
		server.runCommand("clear @a");
		server.runCommand("tp @a " + at.x + " " + at.y + " " + (at.z + 2.5) + " 180 20");
		server.runOnServer(s -> {
			var cart = net.minecraft.world.entity.EntityTypes.MINECART.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
			cart.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
			s.overworld().addFreshEntity(cart);
			((io.github.boxofdog.simpleblock.feature.MinecartCargo.Cart) cart).simpleBlock$setCargo(net.minecraft.world.item.Items.RAW_IRON, 100);
		});
		context.waitTicks(10);
		lookAtPoint(context, at.add(0.0, 0.4, 0.0));
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(io.github.boxofdog.simpleblock.client.train.CargoInspectScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("m13-cargo-inspect");
		String shown = context.computeOnClient(client -> client.gui.screen().getTitle().getString());
		int[] data = context.computeOnClient(client -> {
			var menu = ((io.github.boxofdog.simpleblock.client.train.CargoInspectScreen) client.gui.screen()).getMenu();
			return new int[] {menu.slots.size(), menu.count()};
		});
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(3);
		int cargo = server.computeOnServer(s -> ((io.github.boxofdog.simpleblock.feature.MinecartCargo.Cart) s.overworld().getEntitiesOfClass(
			net.minecraft.world.entity.vehicle.minecart.Minecart.class, new net.minecraft.world.phys.AABB(BlockPos.containing(at)).inflate(2)).getFirst())
			.simpleBlock$count());
		server.runCommand("kill @e[type=minecraft:minecart]");
		SimpleBlockTestLog.info("CLIENT M13 BUG-014 CARGO WINDOW: empty-hand use opened \"{}\" with {} slots, showing {} (server: {} raw iron)", shown,
			data[0], data[1], cargo);
		assertTrue(data[0] == 0 && data[1] == 100 && cargo == 100, "read-only, showing the cart's 100: slots " + data[0] + ", shown " + data[1]);
	}

	/**
	 * BUG-016 performance: frame render times (median, 95th percentile, worst) and frames per second over 300
	 * ticks, looking at a wall with 121 torches, 4 ladder columns and 2 rope lines behind it (all within the 24
	 * blocks Trail Blazer shows), with the Trail Blazer outfit off and on; then on with only a row of torches left.
	 * Logged for the before/after comparison.
	 */
	private static void trailBlazerBenchmark(ClientGameTestContext context, TestServerContext server, String shots) {
		int g = server.computeOnServer(s -> {
			s.overworld().getChunk(TRAIL_X >> 4, 0);
			return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, TRAIL_X, 0);
		});
		server.runCommand("fill " + (TRAIL_X - 14) + " " + (g - 1) + " -26 " + (TRAIL_X + 14) + " " + (g - 1) + " 8 minecraft:stone");
		server.runCommand("fill " + (TRAIL_X - 14) + " " + g + " -26 " + (TRAIL_X + 14) + " " + (g + 10) + " 8 minecraft:air");
		server.runCommand("fill " + (TRAIL_X - 12) + " " + g + " -2 " + (TRAIL_X + 12) + " " + (g + 6) + " -2 minecraft:stone");
		for (int x = -10; x <= 10; x += 2) {
			for (int z = -4; z >= -24; z -= 2) {
				server.runCommand("setblock " + (TRAIL_X + x) + " " + g + " " + z + " minecraft:torch");
			}
		}
		for (int i = 0; i < 4; i++) {
			int x = TRAIL_X - 9 + i * 6;
			server.runCommand("fill " + x + " " + g + " -26 " + x + " " + (g + 5) + " -26 minecraft:stone");
			server.runCommand("fill " + x + " " + g + " -25 " + x + " " + (g + 5) + " -25 minecraft:ladder[facing=south]");
		}
		for (int i = 0; i < 2; i++) {
			int x = TRAIL_X - 5 + i * 10;
			server.runCommand("setblock " + x + " " + (g + 9) + " -14 minecraft:stone");
			server.runCommand("setblock " + x + " " + (g + 8) + " -14 simple_block:spelunker_rope_anchor[support=up]");
			server.runCommand("fill " + x + " " + g + " -14 " + x + " " + (g + 7) + " -14 simple_block:spelunker_rope");
		}
		server.runCommand("clear @a");
		server.runCommand("tp @a " + (TRAIL_X + 0.5) + " " + g + " 3.5 180 10");
		context.waitTicks(20);
		List<String> log = new ArrayList<>();
		for (int run = 0; run < 3; run++) {
			boolean outfit = run > 0;
			if (run == 2) {
				// Sparse: all but a row of 6 torches gone (ladders and ropes too).
				server.runCommand("fill " + (TRAIL_X - 12) + " " + g + " -26 " + (TRAIL_X + 12) + " " + (g + 9) + " -5 minecraft:air");
			}
			if (outfit) {
				server.runCommand("item replace entity @a armor.head with simple_block:headlamp");
				server.runCommand("item replace entity @a armor.chest with simple_block:overalls");
				server.runCommand("item replace entity @a armor.feet with simple_block:spiked_boots");
			} else {
				server.runCommand("clear @a");
			}
			context.waitTicks(40);
			lookAtPoint(context, new Vec3(TRAIL_X + 0.5, g + 1.5, -12.0));
			int ghosts = context.computeOnClient(client -> io.github.boxofdog.simpleblock.client.workwear.TrailBlazerGhosts.ghosts().size());
			FrameTimes.record();
			long t0 = System.nanoTime();
			context.waitTicks(300);
			double seconds = (System.nanoTime() - t0) / 1e9;
			double[] frames = FrameTimes.stop();
			context.takeScreenshot(shots + "-trail-blazer-" + (run == 0 ? "off" : run == 1 ? "on" : "on-sparse"));
			log.add(String.format(java.util.Locale.ROOT, "Trail Blazer %s (%d ghosts): %d frames in %.1f s (%.1f fps), render median %.2f ms, p95 %.2f ms, worst %.2f ms",
				outfit ? "on" : "off", ghosts, (int) frames[0], seconds, frames[0] / seconds, frames[1], frames[2], frames[3]));
		}
		server.runCommand("clear @a");
		SimpleBlockTestLog.info("CLIENT M13 BUG-016 TRAIL BLAZER BENCHMARK: {}", log);
	}

	/**
	 * BUG-011 and BUG-012 at night: while the furnace pours, the client sees the mold's light (11) and the
	 * channel's (9), and lava cinders rise from the mold; with the fuel out mid-cast, no light there and no
	 * cinders. Screenshots of both.
	 */
	private static void casting(ClientGameTestContext context, TestServerContext server, BlockPos front, String shots) {
		BlockPos controller = io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceStructure.controllerFor(front, net.minecraft.core.Direction.NORTH);
		BlockPos moldPos = io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceStructure.mold(controller, net.minecraft.core.Direction.NORTH);
		BlockPos channelPos = io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceStructure.channel(controller, net.minecraft.core.Direction.NORTH);
		server.runCommand("time set midnight");
		io.github.boxofdog.simpleblock.tuning.Tuning.set("blast_furnace.cast_ticks", 2000);
		server.runOnServer(s -> {
			var furnace = (io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceBlockEntity) s.overworld().getBlockEntity(controller);
			furnace.setOre(net.minecraft.world.item.Items.RAW_IRON, 100);
			furnace.items().setItem(io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceBlockEntity.FUEL_SLOT,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 4));
		});
		server.runCommand("tp @a " + (front.getX() + 3.5) + " " + front.getY() + " " + (front.getZ() - 4.5) + " 30 25");
		context.waitTicks(40);
		lookAtPoint(context, Vec3.atCenterOf(moldPos));
		PlayedSounds.LAVA_PARTICLES.set(0);
		context.waitTicks(200);
		int pouringCinders = PlayedSounds.LAVA_PARTICLES.get();
		int[] pouringLight = context.computeOnClient(client -> new int[] {
			client.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, moldPos),
			client.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, channelPos),
			client.level.getBlockState(moldPos).getValue(io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceMoldBlock.FILL)});
		context.takeScreenshot(shots + "-casting-glow");
		// The fuel out mid-cast: the fill holds, but nothing runs.
		server.runOnServer(s -> {
			var furnace = (io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceBlockEntity) s.overworld().getBlockEntity(controller);
			furnace.items().setItem(io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceBlockEntity.FUEL_SLOT, net.minecraft.world.item.ItemStack.EMPTY);
			furnace.setBurnForTest(0);
		});
		context.waitTicks(40);
		PlayedSounds.LAVA_PARTICLES.set(0);
		context.waitTicks(200);
		int stoppedCinders = PlayedSounds.LAVA_PARTICLES.get();
		int[] stoppedLight = context.computeOnClient(client -> new int[] {
			client.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, moldPos),
			client.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, channelPos),
			client.level.getBlockState(moldPos).getValue(io.github.boxofdog.simpleblock.metallurgy.BlastFurnaceMoldBlock.FILL)});
		context.takeScreenshot(shots + "-casting-stopped");
		io.github.boxofdog.simpleblock.tuning.Tuning.reset("blast_furnace.cast_ticks");
		server.runCommand("time set noon");
		SimpleBlockTestLog.info("CLIENT M13 BUG-011/012 CASTING (midnight, 200 ticks each): pouring: mold light {}, channel light {}, fill {}/8, "
			+ "{} cinders; fuel out: mold light {}, channel light {}, fill {}/8, {} cinders", pouringLight[0], pouringLight[1], pouringLight[2],
			pouringCinders, stoppedLight[0], stoppedLight[1], stoppedLight[2], stoppedCinders);
		assertTrue(pouringLight[0] == 11 && pouringLight[1] >= 9, "pouring: the client sees the mold's and channel's light: "
			+ pouringLight[0] + "/" + pouringLight[1]);
		assertTrue(pouringCinders > 0 && pouringCinders < 200, "a few cinders while pouring: " + pouringCinders);
		assertTrue(stoppedLight[0] < 11 && stoppedCinders == 0 && stoppedLight[2] > 0, "stopped mid-cast: no light at the mold, no cinders: "
			+ stoppedLight[0] + ", " + stoppedCinders + " (fill " + stoppedLight[2] + ")");
	}

	/**
	 * BUG-009: the remodelled Spelunker's Rope near and far: a line under a stone overhang down to a coil on
	 * the ground, and one on a side anchor; screenshots only (the art is for the owner to judge).
	 */
	private static void ropeScene(ClientGameTestContext context, TestServerContext server, BlockPos chest) {
		int x = chest.getX() - 3;
		int y = chest.getY();
		int z = chest.getZ() - 1;
		server.runCommand("fill " + (x - 1) + " " + (y + 4) + " " + (z - 1) + " " + (x + 2) + " " + (y + 4) + " " + (z + 1) + " minecraft:stone");
		server.runCommand("setblock " + x + " " + (y + 3) + " " + z + " simple_block:spelunker_rope_anchor[support=up]");
		server.runCommand("setblock " + x + " " + (y + 2) + " " + z + " simple_block:spelunker_rope");
		server.runCommand("setblock " + x + " " + (y + 1) + " " + z + " simple_block:spelunker_rope");
		server.runCommand("setblock " + x + " " + y + " " + z + " simple_block:spelunker_rope_coil");
		// A side anchor on the face of a stone block, facing the camera.
		server.runCommand("setblock " + (x + 2) + " " + (y + 3) + " " + z + " minecraft:stone");
		server.runCommand("setblock " + (x + 2) + " " + (y + 3) + " " + (z + 1) + " simple_block:spelunker_rope_anchor[support=north]");
		server.runCommand("setblock " + (x + 2) + " " + (y + 2) + " " + (z + 1) + " simple_block:spelunker_rope");
		server.runCommand("setblock " + (x + 2) + " " + (y + 1) + " " + (z + 1) + " simple_block:spelunker_rope");
		server.runCommand("clear @a");
		for (double distance : new double[] {4.0, 9.0}) {
			server.runCommand("tp @a " + (x + 1.0) + " " + y + " " + (z + 0.5 + distance) + " 180 0");
			context.waitTicks(5);
			lookAtPoint(context, new Vec3(x + 1.5, y + 1.8, z + 0.5));
			context.waitTicks(3);
			context.takeScreenshot("m13-rope-" + (distance < 6 ? "near" : "far"));
		}
		server.runCommand("fill " + (x - 1) + " " + y + " " + (z - 1) + " " + (x + 2) + " " + (y + 4) + " " + (z + 2) + " minecraft:air");
		server.runCommand("tp @a " + (X + 0.5) + " " + y + " " + (Z + 0.5) + " 180 30");
	}

	/** The chest Sort button, clicked with the real mouse: the chest is sorted, the player's inventory is not. */
	private static void sortButton(ClientGameTestContext context, TestServerContext server, BlockPos chest, String shots) {
		String c = chest.getX() + " " + chest.getY() + " " + chest.getZ();
		server.runCommand("clear @a");
		server.runCommand("data merge block " + c + " {Items:[]}");
		server.runCommand("item replace block " + c + " container.20 with minecraft:cobblestone 40");
		server.runCommand("item replace block " + c + " container.7 with minecraft:dirt 3");
		server.runCommand("item replace block " + c + " container.11 with minecraft:cobblestone 40");
		server.runCommand("item replace entity @a container.22 with minecraft:dirt 5");
		server.runCommand("item replace entity @a container.19 with minecraft:cobblestone 5");
		open(context, chest);
		double[] at = context.computeOnClient(client -> {
			AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) client.gui.screen();
			AbstractContainerScreenAccessor panel = (AbstractContainerScreenAccessor) screen;
			int[] button = InventoryScreenAddons.chestSortButton(screen);
			for (var slot : screen.getMenu().slots) {
				if (slot.isActive() && button[0] < slot.x + 17 && slot.x - 1 < button[0] + button[2] && button[1] < slot.y + 17 && slot.y - 1 < button[1] + button[3]) {
					throw new AssertionError("the Sort button overlaps slot " + slot.index);
				}
			}
			double scale = client.getWindow().getGuiScale();
			return new double[] {(panel.simpleBlock$getLeftPos() + button[0] + button[2] / 2.0) * scale,
				(panel.simpleBlock$getTopPos() + button[1] + button[3] / 2.0) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(3);
		context.takeScreenshot(shots + "-chest-sort-hover");
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(5);
		String sorted = contents(server, chest, 0, 4);
		String mine = playerContents(server, 19, 23);
		close(context);
		SimpleBlockTestLog.info("CLIENT M13 CHEST SORT ({}): chest {} | player 19-22 {}", shots, sorted, mine);
		assertTrue(sorted.equals("3 dirt,64 cobblestone,16 cobblestone,-"), "the chest sorted: " + sorted);
		assertTrue(mine.equals("5 cobblestone,-,-,5 dirt"), "the player's inventory untouched: " + mine);
		server.runCommand("clear @a");
		server.runCommand("data merge block " + c + " {Items:[]}");
	}

	/** Asserts the load bar is on screen and clear of every active slot (and, in the label row, of the label); describes where it is. */
	private static String barCheck(ClientGameTestContext context, String what) {
		String[] result = context.computeOnClient(client -> {
			AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) client.gui.screen();
			int[] bar = InventoryScreenAddons.barBounds(screen);
			AbstractContainerScreenAccessor panel = (AbstractContainerScreenAccessor) screen;
			int left = panel.simpleBlock$getLeftPos();
			int top = panel.simpleBlock$getTopPos();
			boolean onScreen = bar[0] >= 0 && bar[1] >= 0 && bar[2] <= screen.width && bar[3] <= screen.height;
			String overlap = "";
			for (var slot : screen.getMenu().slots) {
				int x0 = left + slot.x - 1;
				int y0 = top + slot.y - 1;
				if (slot.isActive() && bar[0] < x0 + 18 && x0 < bar[2] && bar[1] < y0 + 18 && y0 < bar[3]) {
					overlap += slot.index + " ";
				}
			}
			String place = InventoryScreenAddons.labelRowBar(screen) ? "label row"
				: bar[1] >= top + panel.simpleBlock$getImageHeight() ? "under the panel" : "in the row";
			return new String[] {String.valueOf(onScreen), overlap, place + " y " + (bar[1] - top) + "-" + (bar[3] - top) + " of panel "
				+ panel.simpleBlock$getImageHeight() + ", screen " + screen.height};
		});
		assertTrue(result[0].equals("true"), what + ": the load bar must be on screen: " + result[2]);
		assertTrue(result[1].isEmpty(), what + ": the load bar overlaps slots " + result[1] + ": " + result[2]);
		return what + ": " + result[2];
	}

	private static void open(ClientGameTestContext context, BlockPos chest) {
		lookAtPoint(context, Vec3.atCenterOf(chest));
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(ContainerScreen.class);
		context.waitTicks(3);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(3);
	}

	/** Window position of the centre of the open screen's menu slot. */
	private static double[] at(ClientGameTestContext context, int slot) {
		return context.computeOnClient(client -> {
			AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) client.gui.screen();
			var s = screen.getMenu().slots.get(slot);
			AbstractContainerScreenAccessor panel = (AbstractContainerScreenAccessor) screen;
			double scale = client.getWindow().getGuiScale();
			return new double[] {(panel.simpleBlock$getLeftPos() + s.x + 8) * scale, (panel.simpleBlock$getTopPos() + s.y + 8) * scale};
		});
	}

	/** Right button down on the first slot, glides through the rest in small cursor steps, then up. */
	private static void sweep(ClientGameTestContext context, int[] slots, Runnable midway, int midwayAfter) {
		double[] p = at(context, slots[0]);
		context.getInput().setCursorPos(p[0], p[1]);
		context.waitTicks(1);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(2);
		for (int i = 1; i < slots.length; i++) {
			double[] q = at(context, slots[i]);
			for (int step = 1; step <= 3; step++) {
				context.getInput().setCursorPos(p[0] + (q[0] - p[0]) * step / 3, p[1] + (q[1] - p[1]) * step / 3);
				context.waitTicks(1);
			}
			p = q;
			if (i == midwayAfter && midway != null) {
				midway.run();
			}
		}
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(2);
	}

	private static void click(ClientGameTestContext context, int slot) {
		double[] p = at(context, slot);
		context.getInput().setCursorPos(p[0], p[1]);
		context.waitTicks(1);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(2);
	}

	private static String contents(TestServerContext server, BlockPos pos, int from, int to) {
		return server.computeOnServer(s -> {
			Container container = (Container) s.overworld().getBlockEntity(pos);
			List<String> out = new ArrayList<>();
			for (int i = from; i < to; i++) {
				out.add(describe(container.getItem(i)));
			}
			return String.join(",", out);
		});
	}

	private static String playerContents(TestServerContext server, int from, int to) {
		return server.computeOnServer(s -> {
			ServerPlayer player = s.overworld().players().getFirst();
			List<String> out = new ArrayList<>();
			for (int i = from; i < to; i++) {
				out.add(describe(player.getInventory().getItem(i)));
			}
			return String.join(",", out);
		});
	}

	private static String describe(ItemStack stack) {
		return stack.isEmpty() ? "-" : stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}
}
