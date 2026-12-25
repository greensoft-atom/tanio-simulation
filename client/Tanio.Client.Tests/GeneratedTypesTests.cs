using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Reflection;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Json;

namespace Tanio.Client.Tests
{
    /// <summary>
    /// Every generated type reads an example made from its schema in client/api and writes the same JSON again (csharp-client.md
    /// §8). The examples have a value in every property, numbers above 2^31 in the longs and an unknown property; a second
    /// round has null in every property that may be null. Reflection is only here, in the tests: the library has none.
    /// </summary>
    public static class GeneratedTypesTests
    {
        static readonly string[] Services = { "identity", "player", "ranking", "lobby" };

        public static void Add(List<TestCase> tests)
        {
            foreach (string service in Services)
            {
                string name = service;
                tests.Add(new TestCase { Name = "types: every " + name + " type reads its example and writes it again", Run = () => RoundTrips(name) });
            }
            tests.Add(new TestCase { Name = "types: an enum value this client doesn't know is Unknown and kept as text", Run = UnknownEnum });
            tests.Add(new TestCase { Name = "types: every call of the OpenAPI has its method (and only Auth.refresh is left out)", Run = Calls });
        }

        static JsonValue Spec(string service)
        {
            return JsonValue.Parse(File.ReadAllText(Path.Combine(Program.ClientFolder(), "api", service + ".json")));
        }

        static Task RoundTrips(string service)
        {
            JsonValue spec = Spec(service);
            JsonValue schemas = spec["components"]["schemas"];
            int count = 0;
            foreach (KeyValuePair<string, JsonValue> schema in schemas.Properties)
            {
                if (schema.Key == "JsonNode") continue;
                Type type = typeof(TanioApi).Assembly.GetType("Tanio.Client.Api." + schema.Key);
                Check.True(type != null, "a C# type for " + schema.Key);
                MethodInfo read = type.GetMethod("Read", BindingFlags.Public | BindingFlags.Static);
                foreach (bool nulls in new[] { false, true })
                {
                    JsonValue example = Example(schemas, schema.Value, 0, nulls, false);
                    var withUnknown = new List<KeyValuePair<string, JsonValue>>(example.Properties);
                    withUnknown.Insert(0, new KeyValuePair<string, JsonValue>("zzNewField", JsonValue.Parse("{\"a\":[1,{\"b\":null}]}")));
                    object value = read.Invoke(null, new object[] { new JsonReader(JsonValue.Object(withUnknown).ToJson()) });
                    string written = value.ToString();
                    string expected = Canonical(Example(schemas, schema.Value, 0, nulls, true));
                    Check.Equal(expected, Canonical(JsonValue.Parse(written)), service + ":" + schema.Key + (nulls ? " with nulls" : ""));
                }
                count++;
            }
            Check.True(count > 5, "types were checked: " + count);
            return Task.CompletedTask;
        }

        /// <summary>
        /// A value for every property; nulls: null where the server may send it. written: the JSON that the writer gives back,
        /// which leaves null properties out but keeps the null items of a list or a map.
        /// </summary>
        static JsonValue Example(JsonValue schemas, JsonValue s, int depth, bool nulls, bool written)
        {
            string reference = s["$ref"].AsString();
            if (reference != null)
            {
                string name = reference.Substring(reference.LastIndexOf('/') + 1);
                if (name == "JsonNode") return JsonValue.Parse("{\"any\":[1,\"x\",{\"y\":true}]}");
                return depth > 4 ? JsonValue.Null : Example(schemas, schemas[name], depth + 1, nulls, written);
            }
            if (s["enum"].Count > 0) return s["enum"][s["enum"].Count - 1];
            string type = s["type"].AsString();
            string format = s["format"].AsString();
            switch (type)
            {
                case "integer": return format == "int32" ? JsonValue.Of(-2147483648L) : JsonValue.Of(9007199254740993L);
                case "number": return JsonValue.Of(1.25);
                case "boolean": return JsonValue.True;
                case "string":
                    if (format == "date-time") return JsonValue.Of("2026-12-25T10:00:00.123Z");
                    return JsonValue.Of("탱크 \"tank\"");
                case "array":
                    JsonValue item = Example(schemas, s["items"], depth + 1, nulls, written);
                    return JsonValue.Array(nulls && MayBeNull(s["items"]) ? new[] { item, JsonValue.Null } : new[] { item });
            }
            JsonValue extra = s["additionalProperties"];
            if (extra.Kind == JsonKind.Object && extra.Count > 0)
            {
                var map = new List<KeyValuePair<string, JsonValue>>();
                map.Add(new KeyValuePair<string, JsonValue>("k", Example(schemas, extra, depth + 1, nulls, written)));
                if (nulls && MayBeNull(extra)) map.Add(new KeyValuePair<string, JsonValue>("n", JsonValue.Null));
                return JsonValue.Object(map);
            }
            if (s["properties"].Count == 0) return JsonValue.Parse("{\"free\":[1,2]}");
            var fields = new List<KeyValuePair<string, JsonValue>>();
            foreach (KeyValuePair<string, JsonValue> p in s["properties"].Properties)
            {
                if (nulls && MayBeNull(p.Value))
                {
                    if (!written) fields.Add(new KeyValuePair<string, JsonValue>(p.Key, JsonValue.Null));
                    continue;
                }
                JsonValue value = Example(schemas, p.Value, depth, nulls, written);
                if (!(written && value.IsNull)) fields.Add(new KeyValuePair<string, JsonValue>(p.Key, value));
            }
            return JsonValue.Object(fields);
        }

        /// <summary>Whether the server may send null there: a nullable value, or an object (a reference).</summary>
        static bool MayBeNull(JsonValue s)
        {
            return s["nullable"].AsBool() || s.Has("$ref");
        }

        /// <summary>The JSON with the properties in order of their names; numbers as doubles where they have a fraction.</summary>
        static string Canonical(JsonValue v)
        {
            if (v.Kind == JsonKind.Object)
            {
                return "{" + string.Join(",", v.Properties.OrderBy(p => p.Key, StringComparer.Ordinal)
                    .Select(p => JsonValue.Of(p.Key).ToJson() + ":" + Canonical(p.Value))) + "}";
            }
            if (v.Kind == JsonKind.Array) return "[" + string.Join(",", v.Items.Select(Canonical)) + "]";
            return v.ToJson();
        }

        static Task UnknownEnum()
        {
            WalletEntry entry = JsonReader.Parse("{\"currency\":\"PURPLE\",\"reason\":\"QUEST\",\"delta\":5}", WalletEntry.Read);
            Check.Equal(Currency.Unknown, entry.Currency, "an unknown value");
            Check.Equal("PURPLE", entry.CurrencyRaw, "its text");
            Check.Equal(WalletReason.QUEST, entry.Reason, "a known value");
            string written = entry.ToString();
            Check.True(written.Contains("\"currency\":\"PURPLE\"") && written.Contains("\"reason\":\"QUEST\""), "written again: " + written);
            entry.Currency = Currency.RED;
            Check.True(entry.ToString().Contains("\"currency\":\"RED\""), "a value set by the game wins over the text");
            WalletEntry none = JsonReader.Parse("{\"currency\":null}", WalletEntry.Read);
            Check.Equal(Currency.Unknown, none.Currency, "null");
            Check.True(!none.ToString().Contains("currency"), "null is left out");
            return Task.CompletedTask;
        }

        static Task Calls()
        {
            int calls = 0;
            foreach (string service in Services)
            {
                foreach (KeyValuePair<string, JsonValue> path in Spec(service)["paths"].Properties)
                {
                    foreach (KeyValuePair<string, JsonValue> op in path.Value.Properties)
                    {
                        string id = op.Value["operationId"].AsString();
                        string[] parts = id.Split('.');
                        Type group = typeof(TanioApi).Assembly.GetType("Tanio.Client.Api." + parts[0] + "Calls");
                        string method = char.ToUpperInvariant(parts[1][0]) + parts[1].Substring(1) + "Async";
                        bool has = group != null && group.GetMethod(method) != null;
                        Check.Equal(id != "Auth.refresh", has, "a method for " + id);
                        if (has) calls++;
                        if (has) Check.True(typeof(TanioApi).GetProperty(parts[0]) != null, "api." + parts[0]);
                    }
                }
            }
            Check.True(calls > 80, "calls: " + calls);
            return Task.CompletedTask;
        }
    }
}
