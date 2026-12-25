using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Threading.Tasks;
using Tanio.Client.Game;
using Tanio.Client.Json;

namespace Tanio.Client.Tests
{
    /// <summary>
    /// The game protocol against docs/backend/protocol-vectors.json, which the Java code of the server writes
    /// (game-protocol.md §12): every message is read from its bytes into the fields of the file and written again to the same
    /// bytes; so are the two whole packets. Then the rules of §3.1 for broken and newer packets.
    /// </summary>
    public static class ProtocolVectorTests
    {
        public static void Add(List<TestCase> tests)
        {
            tests.Add(new TestCase { Name = "game: every message of the client reads and writes the bytes of the vectors", Run = () => Messages("clientToServer", false) });
            tests.Add(new TestCase { Name = "game: every message of the server reads and writes the bytes of the vectors", Run = () => Messages("serverToClient", true) });
            tests.Add(new TestCase { Name = "game: the Welcome packet and a busy tick packet, message by message", Run = Packets });
            tests.Add(new TestCase { Name = "game: every message type has a class and a vector", Run = Coverage });
            tests.Add(new TestCase { Name = "game: unknown types and longer bodies are skipped, newer fields too", Run = Newer });
            tests.Add(new TestCase { Name = "game: a broken packet throws and gives no message", Run = Broken });
            tests.Add(new TestCase { Name = "game: lengths of 128 bytes and more, and what the writer refuses", Run = Writer });
            tests.Add(new TestCase { Name = "game: edges of the codec: long items and varints, broken items, a failed write, big counts", Run = Edges });
            tests.Add(new TestCase { Name = "game: game units as the server rounds them", Run = Units });
        }

        static JsonValue vectors;

        static JsonValue Vectors()
        {
            if (vectors == null)
            {
                string file = Path.Combine(Program.ClientFolder(), "..", "docs", "backend", "protocol-vectors.json");
                vectors = JsonValue.Parse(File.ReadAllText(file));
                Check.Equal((long)GameProtocol.Version, vectors["protocolVersion"].AsLong(), "the protocol version of the vectors");
            }
            return vectors;
        }

        static Task Messages(string direction, bool fromServer)
        {
            JsonValue list = Vectors()[direction];
            Check.True(list.Count > 10, direction + " has vectors");
            foreach (JsonValue vector in list.Items)
            {
                string name = vector["name"].AsString();
                byte[] bytes = Hex(vector["hex"].AsString());
                List<GameMessage> read = Read(bytes, fromServer);
                Check.Equal(1, read.Count, name + ": one message");
                GameMessage message = read[0];
                Check.Equal(bytes[0], message.Type, name + ": the type");
                string className = (fromServer ? "" : "Client") + name.Split(' ')[0];
                Check.Equal(className, message.GetType().Name, name + ": the class");
                Check.Equal(Canonical(vector["fields"]), Canonical(Fields(message)), name + ": the fields");
                var writer = new PacketWriter();
                writer.Add(message);
                Check.Equal(vector["hex"].AsString(), Hex(writer.ToArray()), name + ": written again");
            }
            return Task.CompletedTask;
        }

        static Task Packets()
        {
            foreach (JsonValue packet in Vectors()["packets"].Items)
            {
                string name = packet["name"].AsString();
                byte[] bytes = Hex(packet["hex"].AsString());
                var read = new List<ServerMessage>();
                GamePacket.ReadFromServer(bytes, 0, bytes.Length, read);
                string[] expected = packet["messages"].Items.Select(m => m.AsString().Split(' ')[0]).ToArray();
                Check.Equal(string.Join(",", expected), string.Join(",", read.Select(m => m.GetType().Name)), name + ": the messages in order");
                var writer = new PacketWriter();
                foreach (ServerMessage m in read) writer.Add(m);
                Check.Equal(packet["hex"].AsString(), Hex(writer.ToArray()), name + ": written again");

                // the same packet inside a larger buffer, as a socket gives it
                var buffer = new byte[bytes.Length + 7];
                Buffer.BlockCopy(bytes, 0, buffer, 3, bytes.Length);
                var again = new List<ServerMessage>();
                GamePacket.ReadFromServer(buffer, 3, bytes.Length, again);
                Check.Equal(read.Count, again.Count, name + ": read at an offset");
            }
            return Task.CompletedTask;
        }

        static Task Coverage()
        {
            var vectorTypes = new HashSet<byte>();
            foreach (string direction in new[] { "clientToServer", "serverToClient" })
            {
                foreach (JsonValue v in Vectors()[direction].Items) vectorTypes.Add(Hex(v["hex"].AsString())[0]);
            }
            int count = 0;
            foreach (FieldInfo field in typeof(GameMessageType).GetFields(BindingFlags.Public | BindingFlags.Static))
            {
                byte type = (byte)field.GetValue(null);
                GameMessage message = type < 0x40 ? (GameMessage)GamePacket.NewClientMessage(type) : GamePacket.NewServerMessage(type);
                Check.True(message != null, field.Name + " has a class");
                Check.Equal(type, message.Type, field.Name + ": the type of its class");
                Check.True(message.GetType().Name == field.Name || message.GetType().Name == "Client" + field.Name, field.Name + ": the name of its class");
                Check.True(vectorTypes.Contains(type), field.Name + " has a vector");
                count++;
            }
            Check.Equal(vectorTypes.Count, count, "as many types as the vectors have");
            int classes = typeof(GameMessage).Assembly.GetTypes()
                .Count(t => typeof(GameMessage).IsAssignableFrom(t) && !t.IsAbstract && t != typeof(GameClosed));
            Check.Equal(count, classes, "a class for each type and no other (GameClosed is the library's own)");
            Check.True(GamePacket.NewServerMessage(0x7F) == null && GamePacket.NewServerMessage(GameMessageType.Hello) == null, "unknown to the client");
            return Task.CompletedTask;
        }

        static Task Newer()
        {
            // a type of a later version between two known messages, and a Tick with two more bytes at the end of its body
            byte[] bytes = Hex("7F 03 01 02 03  43 08 41 42 0F 00 02 01 AA BB  46 00");
            List<GameMessage> read = Read(bytes, true);
            Check.Equal("Tick,ViewReset", string.Join(",", read.Select(m => m.GetType().Name)), "the unknown type is skipped");
            var tick = (Tick)read[0];
            Check.Equal(1000001u, tick.Number, "the tick");
            Check.Equal((ushort)258, tick.AckSeq, "the fields before the longer part");

            // a RosterAdd item without the guild tag (an older server) and one with a field of a later version after it
            byte[] older = Hex("48 27 02  12 07 2A 00 00 00 04 48 65 72 6F D2 04 00 00 01 00 00 00  12 09 00 00 00 00 01 41 00 00 00 00 00 00 00 00 01 42 FF");
            var roster = (RosterAdd)Read(older, true)[0];
            Check.Equal(2, roster.Tanks.Count, "two tanks");
            Check.Equal("Hero", roster.Tanks[0].Nickname, "the first");
            Check.Equal("", roster.Tanks[0].GuildTag, "no guild tag from an older server");
            Check.Equal("B", roster.Tanks[1].GuildTag, "the second's tag; the byte after it is skipped");
            Check.Equal((byte)9, roster.Tanks[1].TankId, "the second tank");

            // TankEnter with a later field in an item, TankUpdate with the extension of bit 7
            var enter = (TankEnter)Read(Hex("58 0D 01 0B 09 00 05 00 FB 40 02 0F FF 01 77"), true)[0];
            Check.Equal((byte)1, enter.Tanks[0].Flags, "TankEnter: the known fields");
            var update = (TankUpdate)Read(Hex("59 0A 02 09 84 02 02 AA BB 05 08 80"), true)[0];
            Check.Equal(2, update.Tanks.Count, "TankUpdate: two tanks");
            Check.Equal((byte)5, update.Tanks[1].Id, "the extension of the first was skipped");
            Check.Equal((byte)128, update.Tanks[1].Health, "the second's health");

            // SelfState with a bit of a later version: the known fields are read, the rest of the body is skipped
            var state = (SelfState)Read(Hex("51 08 09 02 96 00 5E 01 07 07"), true)[0];
            Check.True(state.Has(SelfStateBits.Health) && state.Has(SelfStateBits.Class), "the mask");
            Check.Equal((ushort)150, state.Health, "the health");
            Check.Equal((byte)7, state.ClassId, "the class; the field of bit 9 after it is skipped");
            return Task.CompletedTask;
        }

        static Task Broken()
        {
            string[] broken =
            {
                "43 06 41 42 0F 00 02",              // the body is longer than the packet
                "43 05 41 42 0F 00 02",              // the body is shorter than a Tick
                "43",                                // no length
                "43 80 80 80 80 80 01",              // a varint of 6 bytes
                "45 FF FF FF FF 1F",                 // a varint above 2^32 - 1
                "49 02 05 09",                       // RosterRemove: 5 ids in 2 bytes
                "48 03 01 09 07",                    // RosterAdd: an item of 9 bytes in 1
                "46 00 4B 02 01 01",                 // a good ViewReset, then a TankDeath without its killer
            };
            foreach (string hex in broken)
            {
                var into = new List<ServerMessage> { new ViewReset() };
                byte[] bytes = Hex(hex);
                Check.Throws<GameProtocolException>(() => GamePacket.ReadFromServer(bytes, 0, bytes.Length, into), hex);
                Check.Equal(1, into.Count, hex + ": nothing added");
            }
            var empty = new List<ServerMessage>();
            GamePacket.ReadFromServer(new byte[0], 0, 0, empty);
            Check.Equal(0, empty.Count, "an empty packet has no message");
            return Task.CompletedTask;
        }

        static Task Writer()
        {
            var enter = new TankEnter();
            for (int i = 1; i <= 30; i++)
            {
                enter.Tanks.Add(new TankEntry { Id = (byte)i, X = (short)(i * -300), Z = (short)(i * 77), Aim = (byte)i, ClassId = 3, Level = 45, Health = 255, Flags = 2 });
            }
            var w = new PacketWriter();
            w.Add(new Tick { Number = 7, AckSeq = GameProtocol.NoInputYet });
            w.Add(enter);
            w.Add(new ViewReset());
            byte[] bytes = w.ToArray();
            // Tick: 8 bytes. TankEnter: type, then the length of 1 + 30 × 11 = 331 bytes as vu in two bytes: CB 02
            Check.Equal((byte)0x58, bytes[8], "TankEnter after the Tick");
            Check.Equal("CB 02", Hex(new[] { bytes[9], bytes[10] }), "a length of 331 bytes");
            Check.Equal(8 + 3 + 331 + 2, bytes.Length, "the whole packet");
            List<GameMessage> read = Read(bytes, true);
            Check.Equal(3, read.Count, "three messages");
            var back = (TankEnter)read[1];
            Check.Equal(30, back.Tanks.Count, "30 tanks");
            Check.Equal((short)-9000, back.Tanks[29].X, "the last one's x");
            Check.Equal(w.Length, w.Segment.Count, "Segment without a copy");
            w.Clear();
            Check.Equal(0, w.Length, "Clear");

            Check.Throws<ArgumentException>(() => new PacketWriter().Add(new ClientHello { Ticket = new string('t', 2049), ClientVersion = "1" }), "a ticket above 2,048 bytes");
            Check.Throws<ArgumentException>(() => new PacketWriter().Add(new ClientHello { Ticket = "t", ClientVersion = "12345678901234567" }), "a version above 16 bytes");
            Check.Throws<ArgumentException>(() => new PacketWriter().Add(new Walls { Cols = 4, Rows = 3, Bits = new byte[1] }), "walls with too few bytes");
            Check.Throws<ArgumentException>(() => new PacketWriter().Add(new SelfState { Mask = 1 << 9 }), "a SelfState bit of a later version");
            var hello = new PacketWriter();
            hello.Add(new ClientHello { Ticket = "t", ClientVersion = null });
            Check.Equal("01 05 01 00 01 74 00", Hex(hello.ToArray()), "null is written as the empty string");

            var walls = new Walls { CellSize = 20, Cols = 4, Rows = 3, Bits = Convert.FromBase64String("YAI=") };
            Check.True(walls.IsWall(1, 1) && walls.IsWall(2, 1) && walls.IsWall(1, 2), "the walls of the vector");
            Check.True(!walls.IsWall(0, 0) && !walls.IsWall(3, 2) && !walls.IsWall(4, 0) && !walls.IsWall(-1, 0), "and the free cells");
            return Task.CompletedTask;
        }

        static Task Edges()
        {
            // a RosterAdd item of 156 bytes: its size is a vu of two bytes; a 5-byte varint in a LifeEnd
            var roster = new RosterAdd();
            roster.Tanks.Add(new RosterEntry { TankId = 3, Nickname = new string('n', 140), Avatar = "A", CannonShape = "", Skin = "", GuildTag = "G" });
            var w = new PacketWriter();
            w.Add(roster);
            w.Add(new LifeEnd { Score = uint.MaxValue, Earned = 1 });
            byte[] bytes = w.ToArray();
            Check.True(Hex(bytes).Contains("FF FF FF FF 0F"), "uint.MaxValue as a 5-byte varint");
            List<GameMessage> read = Read(bytes, true);
            Check.Equal(140, ((RosterAdd)read[0]).Tanks[0].Nickname.Length, "the long item back");
            Check.Equal("G", ((RosterAdd)read[0]).Tanks[0].GuildTag, "its last field");
            Check.Equal(uint.MaxValue, ((LifeEnd)read[1]).Score, "the varint back");

            // the writer again after Clear; a message that can't be written leaves nothing behind
            w.Clear();
            w.Add(new ClientPing { ClientTime = 5 });
            Check.Throws<ArgumentException>(() => w.Add(new ClientHello { Ticket = "t", ClientVersion = new string('v', 17) }), "a version of 17 bytes");
            w.Add(new ClientRespawn());
            Check.Equal("09 04 05 00 00 00 07 00", Hex(w.ToArray()), "the Ping, nothing of the Hello, the Respawn");
            Check.Throws<ArgumentException>(() => new PacketWriter().Add(new TankUpdate { Tanks = { new TankChange { Id = 1, Mask = TankChangeBits.SmallMove | TankChangeBits.Move } } }), "both move bits");

            string[] broken =
            {
                "58 03 01 01 09",           // a TankEnter item of 1 byte: shorter than its fields
                "59 04 01 09 80 09",        // a TankUpdate extension longer than the message
                "46 00 7F 80",              // an unknown type at the end whose 2-byte length is cut
                "7F 80 01 00",              // an unknown type with a length of 128 in a packet of 4 bytes
            };
            foreach (string hex in broken)
            {
                byte[] b = Hex(hex);
                Check.Throws<GameProtocolException>(() => GamePacket.ReadFromServer(b, 0, b.Length, new List<ServerMessage>()), hex);
            }
            byte[] skipped = Hex("7F 81 01 " + string.Join(" ", Enumerable.Repeat("AB", 129)) + " 46 00");
            Check.Equal("ViewReset", string.Join(",", Read(skipped, true).Select(m => m.GetType().Name)), "an unknown type of 129 bytes is skipped");
            Check.Throws<ArgumentOutOfRangeException>(() => GamePacket.ReadFromServer(new byte[16], 10, int.MaxValue, new List<ServerMessage>()), "a count beyond the array");

            // a count of 59,997 tanks in a packet of 60 KB of zeros: it fails without taking megabytes first
            var big = new byte[60 * 1024];
            big[0] = 0x48;
            big[1] = 0xFB; big[2] = 0xDF; big[3] = 0x03; // the length 61,435
            big[4] = 0xDD; big[5] = 0xD4; big[6] = 0x03; // n = 59,997
            long before = GC.GetAllocatedBytesForCurrentThread();
            Check.Throws<GameProtocolException>(() => GamePacket.ReadFromServer(big, 0, big.Length, new List<ServerMessage>()), "the broken roster");
            long taken = GC.GetAllocatedBytesForCurrentThread() - before;
            Check.True(taken < 300 * 1024, "little memory for a broken count: " + taken + " bytes");
            return Task.CompletedTask;
        }

        static Task Units()
        {
            Check.Equal((short)800, GameUnits.UnitsToPos(12.5f), "pos 12.5 u");
            Check.Equal((short)-208, GameUnits.UnitsToPos(-3.25f), "pos -3.25 u");
            Check.Equal((short)1, GameUnits.UnitsToPos(1 / 128f), "half a step rounds up, as Java");
            Check.Equal((short)0, GameUnits.UnitsToPos(-1 / 128f), "-half a step rounds up too");
            Check.Equal(short.MaxValue, GameUnits.UnitsToPos(1000f), "kept inside the range");
            Check.Equal(12.5f, GameUnits.PosToUnits(800), "back");
            Check.Equal((ushort)16384, GameUnits.DegreesToAng16(90f), "90°");
            Check.Equal((ushort)49152, GameUnits.DegreesToAng16(-90f), "-90° wraps");
            Check.Equal((ushort)0, GameUnits.DegreesToAng16(360f), "360° is 0");
            Check.Equal((ushort)16384, GameUnits.RadiansToAng16((float)(Math.PI / 2)), "π/2");
            Check.Equal(90f, GameUnits.Ang16ToDegrees(16384), "back in degrees");
            Check.Equal(180f, GameUnits.Ang8ToDegrees(128), "ang8");
            Check.Equal((sbyte)127, GameUnits.MoveAxis(1.5f), "a move longer than 1");
            Check.Equal((sbyte)-127, GameUnits.MoveAxis(-1f), "full to the left");
            Check.Equal((sbyte)64, GameUnits.MoveAxis(0.5f), "half: 63.5 rounds up");
            Check.Equal((sbyte)0, GameUnits.MoveAxis(float.NaN), "NaN");
            Check.Equal(23f, GameUnits.Speed16ToUnits(5888), "speed16");
            Check.Equal(9f, GameUnits.DroneOffsetToUnits(36), "a drone place");
            Check.Equal(1f, GameUnits.Frac8ToShare(255), "frac8");
            Check.Equal((sbyte)127, GameUnits.MoveAxis(float.PositiveInfinity), "+infinity");
            Check.Equal((sbyte)-127, GameUnits.MoveAxis(float.NegativeInfinity), "-infinity");
            Check.Equal((short)0, GameUnits.UnitsToPos(float.NaN), "pos of NaN");
            Check.Equal(short.MinValue, GameUnits.UnitsToPos(float.NegativeInfinity), "pos of -infinity");
            Check.Equal((ushort)0, GameUnits.DegreesToAng16(float.PositiveInfinity), "the angle of infinity");
            Check.Equal((ushort)0, GameUnits.DegreesToAng16(float.NaN), "the angle of NaN");
            Check.Equal((ushort)16384, GameUnits.DegreesToAng16(90f + 360f * 1000), "far around");
            Check.Equal(2, GameUnits.SerialDiff16(1, 65535), "seq 1 is newer than 65535");
            Check.Equal(-2, GameUnits.SerialDiff16(65535, 1), "and 65535 older than 1");
            return Task.CompletedTask;
        }

        // ---- helpers ----

        static List<GameMessage> Read(byte[] bytes, bool fromServer)
        {
            if (fromServer)
            {
                var server = new List<ServerMessage>();
                GamePacket.ReadFromServer(bytes, 0, bytes.Length, server);
                return server.Cast<GameMessage>().ToList();
            }
            var client = new List<ClientMessage>();
            GamePacket.ReadFromClient(bytes, 0, bytes.Length, client);
            return client.Cast<GameMessage>().ToList();
        }

        static byte[] Hex(string hex)
        {
            string[] parts = hex.Split(new[] { ' ' }, StringSplitOptions.RemoveEmptyEntries);
            return parts.Select(p => byte.Parse(p, NumberStyles.HexNumber, CultureInfo.InvariantCulture)).ToArray();
        }

        static string Hex(byte[] bytes)
        {
            return string.Join(" ", bytes.Select(b => b.ToString("X2", CultureInfo.InvariantCulture)));
        }

        /// <summary>A message as the "fields" of the vectors: the public fields with camelCase names, nested where the file nests.</summary>
        static JsonValue Fields(object o)
        {
            var self = o as SelfState;
            if (self != null) return SelfStateFields(self);
            var fields = new List<KeyValuePair<string, JsonValue>>();
            foreach (FieldInfo f in o.GetType().GetFields(BindingFlags.Public | BindingFlags.Instance))
            {
                string name = o is Tick && f.Name == "Number" ? "tick" : char.ToLowerInvariant(f.Name[0]) + f.Name.Substring(1);
                fields.Add(new KeyValuePair<string, JsonValue>(name, Value(f.GetValue(o))));
            }
            return JsonValue.Object(fields);
        }

        static JsonValue Value(object v)
        {
            if (v == null) return JsonValue.Null;
            if (v is string) return JsonValue.Of((string)v);
            if (v is byte[]) return JsonValue.Of(Convert.ToBase64String((byte[])v));
            if (v is float || v is double) return JsonValue.Of(Convert.ToDouble(v, CultureInfo.InvariantCulture));
            if (v is Enum) return JsonValue.Of(Convert.ToInt64(v, CultureInfo.InvariantCulture));
            if (v is IConvertible) return JsonValue.Of(Convert.ToInt64(v, CultureInfo.InvariantCulture));
            if (v is TankChange) return TankChangeFields((TankChange)v);
            if (v is IEnumerable) return JsonValue.Array(((IEnumerable)v).Cast<object>().Select(Value));
            return Fields(v);
        }

        static JsonValue TankChangeFields(TankChange t)
        {
            var f = new List<KeyValuePair<string, JsonValue>>();
            Add(f, "id", t.Id);
            if (t.Has(TankChangeBits.SmallMove))
            {
                Add(f, "dx", t.Dx);
                Add(f, "dz", t.Dz);
            }
            if (t.Has(TankChangeBits.Move))
            {
                Add(f, "x", t.X);
                Add(f, "z", t.Z);
            }
            if (t.Has(TankChangeBits.Aim)) Add(f, "aim", t.Aim);
            if (t.Has(TankChangeBits.Health)) Add(f, "health", t.Health);
            if (t.Has(TankChangeBits.Level)) Add(f, "level", t.Level);
            if (t.Has(TankChangeBits.Class)) Add(f, "classId", t.ClassId);
            if (t.Has(TankChangeBits.Flags)) Add(f, "flags", t.Flags);
            Add(f, "mask", t.Mask);
            return JsonValue.Object(f);
        }

        static JsonValue SelfStateFields(SelfState s)
        {
            var f = new List<KeyValuePair<string, JsonValue>>();
            if (s.Has(SelfStateBits.Health)) f.Add(Pair("health", Obj("health", s.Health, "maxHealth", s.MaxHealth)));
            if (s.Has(SelfStateBits.Exp)) f.Add(Pair("exp", Obj("exp", s.Exp, "level", s.Level)));
            if (s.Has(SelfStateBits.SkillPoints)) f.Add(Pair("skillPoints", Obj("unspent", s.Unspent, "points", s.Points.ToList())));
            if (s.Has(SelfStateBits.Class)) Add(f, "classId", s.ClassId);
            if (s.Has(SelfStateBits.Buff)) f.Add(Pair("buff", Obj("buffId", s.BuffId, "canChoose", s.CanChooseBuff)));
            if (s.Has(SelfStateBits.ClassChoice)) Add(f, "classChoice", s.ClassChoice);
            if (s.Has(SelfStateBits.Stats)) f.Add(Pair("stats", Obj("values", s.Stats, "speedLimit", s.SpeedLimit, "scale", s.Scale)));
            if (s.Has(SelfStateBits.Flags)) Add(f, "flags", s.Flags);
            if (s.Has(SelfStateBits.Items)) Add(f, "items", s.Items);
            Add(f, "mask", s.Mask);
            return JsonValue.Object(f);
        }

        static void Add(List<KeyValuePair<string, JsonValue>> fields, string name, object value)
        {
            fields.Add(Pair(name, Value(value)));
        }

        static KeyValuePair<string, JsonValue> Pair(string name, JsonValue value)
        {
            return new KeyValuePair<string, JsonValue>(name, value);
        }

        static JsonValue Obj(params object[] namesAndValues)
        {
            var f = new List<KeyValuePair<string, JsonValue>>();
            for (int i = 0; i < namesAndValues.Length; i += 2) Add(f, (string)namesAndValues[i], namesAndValues[i + 1]);
            return JsonValue.Object(f);
        }

        /// <summary>Sorted names; a number with no fraction as an integer, so 4.0 and 4 are the same.</summary>
        static string Canonical(JsonValue v)
        {
            switch (v.Kind)
            {
                case JsonKind.Object:
                    return "{" + string.Join(",", v.Properties.OrderBy(p => p.Key, StringComparer.Ordinal)
                        .Select(p => JsonValue.Of(p.Key).ToJson() + ":" + Canonical(p.Value))) + "}";
                case JsonKind.Array:
                    return "[" + string.Join(",", v.Items.Select(Canonical)) + "]";
                case JsonKind.Number:
                    double d = v.AsDouble();
                    return d == Math.Floor(d) && Math.Abs(d) < 1e15 ? ((long)d).ToString(CultureInfo.InvariantCulture) : d.ToString("R", CultureInfo.InvariantCulture);
                default:
                    return v.ToJson();
            }
        }
    }
}
