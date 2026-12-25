using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;

namespace Tanio.Client.Json
{
    /// <summary>A type that writes itself as a JSON object (all generated types).</summary>
    public interface IJsonObject
    {
        void Write(JsonWriter writer);
    }

    /// <summary>
    /// Writes compact JSON. Objects: <c>BeginObject()</c>, then <c>Name("x").Long(1)</c> for each property, <c>EndObject()</c>.
    /// The commas come by themselves. Numbers use the invariant culture, whatever the phone's language is.
    /// </summary>
    public sealed class JsonWriter
    {
        const int MaxDepth = 64;

        readonly StringBuilder text = new StringBuilder(256);
        readonly bool[] first = new bool[MaxDepth + 1];
        readonly bool[] isObject = new bool[MaxDepth + 1];
        int depth;
        bool afterName;

        public JsonWriter BeginObject()
        {
            BeforeValue();
            text.Append('{');
            Push(true);
            return this;
        }

        public JsonWriter EndObject()
        {
            Pop(true);
            text.Append('}');
            return this;
        }

        public JsonWriter BeginArray()
        {
            BeforeValue();
            text.Append('[');
            Push(false);
            return this;
        }

        public JsonWriter EndArray()
        {
            Pop(false);
            text.Append(']');
            return this;
        }

        public JsonWriter Name(string name)
        {
            if (depth == 0 || afterName || !isObject[depth]) throw new InvalidOperationException("JSON: a name outside an object");
            if (!first[depth]) text.Append(',');
            first[depth] = false;
            Quote(name);
            text.Append(':');
            afterName = true;
            return this;
        }

        public JsonWriter String(string value)
        {
            if (value == null) return Null();
            BeforeValue();
            Quote(value);
            return this;
        }

        public JsonWriter Long(long value)
        {
            BeforeValue();
            text.Append(value.ToString(CultureInfo.InvariantCulture));
            return this;
        }

        public JsonWriter Double(double value)
        {
            if (double.IsNaN(value) || double.IsInfinity(value)) throw new ArgumentException("JSON has no NaN or Infinity");
            BeforeValue();
            text.Append(value.ToString("R", CultureInfo.InvariantCulture));
            return this;
        }

        /// <summary>A number as it was read (checked by the reader), so that no digit is lost.</summary>
        internal JsonWriter RawNumber(string number)
        {
            BeforeValue();
            text.Append(number);
            return this;
        }

        public JsonWriter Bool(bool value)
        {
            BeforeValue();
            text.Append(value ? "true" : "false");
            return this;
        }

        public JsonWriter Null()
        {
            BeforeValue();
            text.Append("null");
            return this;
        }

        public JsonWriter DateTime(DateTime value)
        {
            return String(JsonTime.Format(value));
        }

        /// <summary>An object of a generated type, or null.</summary>
        public JsonWriter Object(IJsonObject value)
        {
            if (value == null) return Null();
            value.Write(this);
            return this;
        }

        public JsonWriter Value(JsonValue value)
        {
            if (value == null) return Null();
            value.Write(this);
            return this;
        }

        /// <summary>A list, or null. <paramref name="write"/> writes one item.</summary>
        public JsonWriter List<T>(IList<T> items, Action<JsonWriter, T> write)
        {
            if (items == null) return Null();
            BeginArray();
            foreach (T item in items) write(this, item);
            return EndArray();
        }

        /// <summary>An object of names and values, or null.</summary>
        public JsonWriter Map<T>(IDictionary<string, T> map, Action<JsonWriter, T> write)
        {
            if (map == null) return Null();
            BeginObject();
            foreach (KeyValuePair<string, T> entry in map)
            {
                Name(entry.Key);
                write(this, entry.Value);
            }
            return EndObject();
        }

        public override string ToString()
        {
            if (depth != 0 || afterName) throw new InvalidOperationException("JSON: an object or array isn't closed");
            return text.ToString();
        }

        void BeforeValue()
        {
            if (afterName)
            {
                afterName = false;
                return;
            }
            if (depth == 0)
            {
                if (text.Length > 0) throw new InvalidOperationException("JSON: a second value at the top");
                return;
            }
            if (isObject[depth]) throw new InvalidOperationException("JSON: a value in an object without a name");
            if (!first[depth]) text.Append(',');
            first[depth] = false;
        }

        void Push(bool asObject)
        {
            if (depth == MaxDepth) throw new InvalidOperationException("JSON: more than " + MaxDepth + " levels");
            depth++;
            first[depth] = true;
            isObject[depth] = asObject;
        }

        void Pop(bool asObject)
        {
            if (depth == 0 || afterName) throw new InvalidOperationException("JSON: nothing to close");
            if (isObject[depth] != asObject)
            {
                throw new InvalidOperationException(asObject ? "JSON: an array closed as an object" : "JSON: an object closed as an array");
            }
            depth--;
        }

        void Quote(string value)
        {
            text.Append('"');
            int start = 0;
            for (int i = 0; i < value.Length; i++)
            {
                char c = value[i];
                string escape = null;
                switch (c)
                {
                    case '"': escape = "\\\""; break;
                    case '\\': escape = "\\\\"; break;
                    case '\n': escape = "\\n"; break;
                    case '\r': escape = "\\r"; break;
                    case '\t': escape = "\\t"; break;
                    case '\b': escape = "\\b"; break;
                    case '\f': escape = "\\f"; break;
                    default:
                        if (c < ' ') escape = "\\u" + ((int)c).ToString("x4", CultureInfo.InvariantCulture);
                        break;
                }
                if (escape == null) continue;
                text.Append(value, start, i - start).Append(escape);
                start = i + 1;
            }
            text.Append(value, start, value.Length - start).Append('"');
        }
    }
}
