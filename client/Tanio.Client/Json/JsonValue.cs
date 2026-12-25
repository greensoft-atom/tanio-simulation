using System;
using System.Collections.Generic;
using System.Globalization;

namespace Tanio.Client.Json
{
    /// <summary>
    /// Any JSON value as a small tree, for the fields that are free JSON (JsonNode in Java: item names and attributes, quest
    /// rewards, lobby messages this client doesn't know). A missing property or item reads as <see cref="Null"/>, so
    /// <c>v["a"]["b"].AsLong()</c> never throws.
    /// </summary>
    public sealed class JsonValue
    {
        public static readonly JsonValue Null = new JsonValue(JsonKind.Null, null, null, null);
        public static readonly JsonValue True = new JsonValue(JsonKind.Bool, "true", null, null);
        public static readonly JsonValue False = new JsonValue(JsonKind.Bool, "false", null, null);

        static readonly List<JsonValue> NoItems = new List<JsonValue>();
        static readonly List<KeyValuePair<string, JsonValue>> NoFields = new List<KeyValuePair<string, JsonValue>>();

        readonly string text; // the string, the number as written, or true/false
        readonly List<JsonValue> items;
        readonly List<KeyValuePair<string, JsonValue>> fields;

        JsonValue(JsonKind kind, string text, List<JsonValue> items, List<KeyValuePair<string, JsonValue>> fields)
        {
            Kind = kind;
            this.text = text;
            this.items = items;
            this.fields = fields;
        }

        public JsonKind Kind { get; private set; }

        public bool IsNull { get { return Kind == JsonKind.Null; } }

        public static JsonValue Of(string value)
        {
            return value == null ? Null : new JsonValue(JsonKind.String, value, null, null);
        }

        public static JsonValue Of(long value)
        {
            return new JsonValue(JsonKind.Number, value.ToString(CultureInfo.InvariantCulture), null, null);
        }

        public static JsonValue Of(double value)
        {
            if (double.IsNaN(value) || double.IsInfinity(value)) throw new ArgumentException("JSON has no NaN or Infinity");
            return new JsonValue(JsonKind.Number, value.ToString("R", CultureInfo.InvariantCulture), null, null);
        }

        public static JsonValue Of(bool value)
        {
            return value ? True : False;
        }

        public static JsonValue Array(IEnumerable<JsonValue> items)
        {
            var list = new List<JsonValue>();
            foreach (JsonValue item in items) list.Add(item ?? Null);
            return new JsonValue(JsonKind.Array, null, list, null);
        }

        /// <summary>An object with these properties in this order.</summary>
        public static JsonValue Object(IEnumerable<KeyValuePair<string, JsonValue>> properties)
        {
            var list = new List<KeyValuePair<string, JsonValue>>();
            foreach (KeyValuePair<string, JsonValue> property in properties)
            {
                list.Add(new KeyValuePair<string, JsonValue>(property.Key, property.Value ?? Null));
            }
            return new JsonValue(JsonKind.Object, null, null, list);
        }

        public static JsonValue Parse(string json)
        {
            return JsonReader.Parse(json, Read);
        }

        /// <summary>The property, or <see cref="Null"/> if there is none (or this isn't an object).</summary>
        public JsonValue this[string name]
        {
            get
            {
                if (fields != null)
                {
                    for (int i = 0; i < fields.Count; i++)
                    {
                        if (fields[i].Key == name) return fields[i].Value;
                    }
                }
                return Null;
            }
        }

        /// <summary>The item, or <see cref="Null"/> if there is none (or this isn't an array).</summary>
        public JsonValue this[int index]
        {
            get { return items != null && index >= 0 && index < items.Count ? items[index] : Null; }
        }

        /// <summary>The number of items or properties.</summary>
        public int Count
        {
            get { return items != null ? items.Count : fields != null ? fields.Count : 0; }
        }

        public bool Has(string name)
        {
            if (fields == null) return false;
            foreach (KeyValuePair<string, JsonValue> field in fields)
            {
                if (field.Key == name) return true;
            }
            return false;
        }

        public IReadOnlyList<JsonValue> Items { get { return items ?? NoItems; } }

        public IReadOnlyList<KeyValuePair<string, JsonValue>> Properties { get { return fields ?? NoFields; } }

        /// <summary>The string, or null if this isn't one.</summary>
        public string AsString()
        {
            return Kind == JsonKind.String ? text : null;
        }

        /// <summary>The number as a long (0 if this isn't a whole number).</summary>
        public long AsLong()
        {
            long value;
            return Kind == JsonKind.Number && long.TryParse(text, NumberStyles.AllowLeadingSign, CultureInfo.InvariantCulture, out value)
                ? value : 0;
        }

        public int AsInt()
        {
            long value = AsLong();
            return value < int.MinValue || value > int.MaxValue ? 0 : (int)value;
        }

        public double AsDouble()
        {
            double value;
            return Kind == JsonKind.Number && double.TryParse(text, NumberStyles.Float, CultureInfo.InvariantCulture, out value)
                ? value : 0;
        }

        public bool AsBool()
        {
            return Kind == JsonKind.Bool && text == "true";
        }

        public static JsonValue Read(JsonReader reader)
        {
            switch (reader.Peek())
            {
                case JsonKind.Null:
                    reader.ReadNull();
                    return Null;
                case JsonKind.Bool:
                    return Of(reader.ReadBool());
                case JsonKind.Number:
                    return new JsonValue(JsonKind.Number, reader.ReadNumberToken(), null, null);
                case JsonKind.String:
                    return new JsonValue(JsonKind.String, reader.ReadStringToken(), null, null);
                case JsonKind.Array:
                    var list = new List<JsonValue>();
                    reader.BeginArray();
                    while (reader.NextItem()) list.Add(Read(reader));
                    return new JsonValue(JsonKind.Array, null, list, null);
                default:
                    var fields = new List<KeyValuePair<string, JsonValue>>();
                    reader.BeginObject();
                    string name;
                    while (reader.NextProperty(out name)) fields.Add(new KeyValuePair<string, JsonValue>(name, Read(reader)));
                    return new JsonValue(JsonKind.Object, null, null, fields);
            }
        }

        public void Write(JsonWriter writer)
        {
            switch (Kind)
            {
                case JsonKind.Null: writer.Null(); break;
                case JsonKind.Bool: writer.Bool(text == "true"); break;
                case JsonKind.Number: writer.RawNumber(text); break;
                case JsonKind.String: writer.String(text); break;
                case JsonKind.Array:
                    writer.BeginArray();
                    foreach (JsonValue item in items) item.Write(writer);
                    writer.EndArray();
                    break;
                default:
                    writer.BeginObject();
                    foreach (KeyValuePair<string, JsonValue> field in fields)
                    {
                        writer.Name(field.Key);
                        field.Value.Write(writer);
                    }
                    writer.EndObject();
                    break;
            }
        }

        public string ToJson()
        {
            var writer = new JsonWriter();
            Write(writer);
            return writer.ToString();
        }

        public override string ToString()
        {
            return ToJson();
        }
    }
}
