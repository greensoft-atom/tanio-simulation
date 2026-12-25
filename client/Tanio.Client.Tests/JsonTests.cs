using System;
using System.Collections.Generic;
using System.Threading.Tasks;
using Tanio.Client.Json;

namespace Tanio.Client.Tests
{
    /// <summary>The JSON reader and writer (csharp-client.md §3).</summary>
    public static class JsonTests
    {
        public static void Add(List<TestCase> tests)
        {
            tests.Add(new TestCase { Name = "json: values, escapes and Unicode read and write back", Run = RoundTrip });
            tests.Add(new TestCase { Name = "json: numbers above 2^31, nulls and lenient nulls", Run = Numbers });
            tests.Add(new TestCase { Name = "json: unknown properties are skipped, whatever they hold", Run = Skipping });
            tests.Add(new TestCase { Name = "json: broken texts are refused with JsonException", Run = Broken });
            tests.Add(new TestCase { Name = "json: times with 0 to 9 fraction digits, written as UTC", Run = Times });
            tests.Add(new TestCase { Name = "json: the writer refuses wrong orders and uses the invariant culture", Run = Writer });
        }

        static Task RoundTrip()
        {
            string text = "{\"name\":\"탱크 \\\"Hero\\\"\\n\\t\\\\/\\u0001\",\"list\":[1,-2.5,1e3,true,false,null,{}],\"empty\":[],"
                + "\"emoji\":\"\\ud83d\\ude00\",\"slash\":\"a\\/b\"}";
            JsonValue value = JsonValue.Parse(text);
            Check.Equal("탱크 \"Hero\"\n\t\\/\u0001", value["name"].AsString(), "escapes");
            Check.Equal("\U0001F600", value["emoji"].AsString(), "a surrogate pair");
            Check.Equal("a/b", value["slash"].AsString(), "an escaped slash");
            Check.Equal(7, value["list"].Count, "items");
            Check.Equal(-2.5, value["list"][1].AsDouble(), "a fraction");
            Check.Equal(1000.0, value["list"][2].AsDouble(), "an exponent");
            Check.True(value["list"][5].IsNull, "null");
            Check.True(value["missing"]["deeper"][3].IsNull, "missing parts read as null");
            string again = value.ToJson();
            Check.Equal("{\"name\":\"탱크 \\\"Hero\\\"\\n\\t\\\\/\\u0001\",\"list\":[1,-2.5,1e3,true,false,null,{}],\"empty\":[],"
                + "\"emoji\":\"\U0001F600\",\"slash\":\"a/b\"}", again, "written again (numbers as they were read)");
            Check.Equal(again, JsonValue.Parse(again).ToJson(), "stable");
            return Task.CompletedTask;
        }

        static Task Numbers()
        {
            var r = new JsonReader("[9007199254740993, -9223372036854775808, null, null, null, 2147483647]");
            r.BeginArray();
            r.NextItem();
            Check.Equal(9007199254740993L, r.ReadLong(), "a long above 2^53");
            r.NextItem();
            Check.Equal(long.MinValue, r.ReadLong(), "the smallest long");
            r.NextItem();
            Check.Equal(0L, r.ReadLong(), "null where a long is expected");
            r.NextItem();
            Check.Equal(null, r.ReadNullableInt(), "null as int?");
            r.NextItem();
            Check.Equal(false, r.ReadBool(), "null where a bool is expected");
            r.NextItem();
            Check.Equal(int.MaxValue, r.ReadInt(), "the biggest int");
            Check.True(!r.NextItem(), "the end");
            Check.Throws<JsonException>(() => JsonReader.Parse("2147483648", x => x.ReadInt()), "an int too big");
            Check.Throws<JsonException>(() => JsonReader.Parse("1.5", x => x.ReadLong()), "a fraction as long");
            Check.Throws<JsonException>(() => JsonReader.Parse("99999999999999999999", x => x.ReadLong()), "a long too big");
            Check.Equal(1.5, JsonReader.Parse("1.5", x => x.ReadDouble()), "a double");
            return Task.CompletedTask;
        }

        static Task Skipping()
        {
            string text = "{\"a\":1,\"new\":{\"x\":[1,{\"y\":\"}]\"}],\"z\":null},\"b\":\"two\",\"more\":[[],[[]]],\"c\":true}";
            var r = new JsonReader(text);
            var seen = new List<string>();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                if (name == "a") seen.Add("a=" + r.ReadLong());
                else if (name == "b") seen.Add("b=" + r.ReadString());
                else if (name == "c") seen.Add("c=" + r.ReadBool());
                else r.Skip();
            }
            r.End();
            Check.Equal("a=1 b=two c=True", string.Join(" ", seen), "the known properties");
            return Task.CompletedTask;
        }

        static Task Broken()
        {
            string[] broken =
            {
                "", " ", "{", "[1,]", "{\"a\":1,}", "{\"a\" 1}", "[1 2]", "\"open", "\"bad \\x escape\"", "\"\\u12\"", "tru", "nul",
                "01", "-", "1.", "1e", "[1]]", "{\"a\":1}x", "\"tab\there\"", "{'a':1}", "[" + new string('[', 70) + new string(']', 71),
            };
            foreach (string text in broken)
            {
                Check.Throws<JsonException>(() => JsonValue.Parse(text), "refused: " + text);
            }
            return Task.CompletedTask;
        }

        static Task Times()
        {
            string[][] cases =
            {
                new[] { "\"2026-12-25T10:00:00Z\"", "2026-12-25T10:00:00Z" },
                new[] { "\"2026-12-25T10:00:00.5Z\"", "2026-12-25T10:00:00.5Z" },
                new[] { "\"2026-12-25T10:00:00.123456Z\"", "2026-12-25T10:00:00.123456Z" },
                new[] { "\"2026-12-25T10:00:00.123456789Z\"", "2026-12-25T10:00:00.1234567Z" },
                new[] { "\"2026-12-25T19:00:00+09:00\"", "2026-12-25T10:00:00Z" },
            };
            foreach (string[] c in cases)
            {
                DateTime time = JsonReader.Parse(c[0], r => r.ReadDateTime());
                Check.Equal(DateTimeKind.Utc, time.Kind, "UTC: " + c[0]);
                Check.Equal(c[1], JsonTime.Format(time), "written: " + c[0]);
            }
            Check.Equal(null, JsonReader.Parse("null", r => r.ReadNullableDateTime()), "null");
            Check.Throws<JsonException>(() => JsonReader.Parse("\"yesterday\"", r => r.ReadDateTime()), "not a time");
            return Task.CompletedTask;
        }

        static Task Writer()
        {
            var culture = System.Globalization.CultureInfo.CurrentCulture;
            try
            {
                System.Globalization.CultureInfo.CurrentCulture = new System.Globalization.CultureInfo("de-DE");
                var w = new JsonWriter();
                w.BeginObject().Name("d").Double(1.5).Name("l").Long(-3).Name("s").String("a\"b\u0002").Name("n").Null()
                    .Name("list").List(new List<long> { 1, 2 }, (x, v) => x.Long(v)).Name("map")
                    .Map(new Dictionary<string, bool> { { "k", true } }, (x, v) => x.Bool(v)).EndObject();
                Check.Equal("{\"d\":1.5,\"l\":-3,\"s\":\"a\\\"b\\u0002\",\"n\":null,\"list\":[1,2],\"map\":{\"k\":true}}", w.ToString(),
                    "compact JSON with a German culture");
            }
            finally
            {
                System.Globalization.CultureInfo.CurrentCulture = culture;
            }
            Check.Throws<InvalidOperationException>(() => new JsonWriter().Name("x"), "a name outside an object");
            Check.Throws<InvalidOperationException>(() => new JsonWriter().BeginObject().ToString(), "an object not closed");
            Check.Throws<InvalidOperationException>(() => new JsonWriter().Long(1).Long(2), "two values at the top");
            Check.Throws<ArgumentException>(() => new JsonWriter().Double(double.NaN), "NaN");
            return Task.CompletedTask;
        }
    }
}
