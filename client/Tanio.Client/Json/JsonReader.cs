using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;

namespace Tanio.Client.Json
{
    /// <summary>What the next value is.</summary>
    public enum JsonKind { Null, Bool, Number, String, Array, Object }

    /// <summary>The text isn't JSON, or not the JSON that was expected.</summary>
    public sealed class JsonException : Exception
    {
        public JsonException(string message) : base(message) { }
    }

    /// <summary>
    /// A pull reader over a JSON text (RFC 8259), without reflection. Objects: <c>BeginObject</c>, then
    /// <c>while (r.NextProperty(out name))</c> read or <c>Skip</c> each value. Arrays: <c>BeginArray</c>, then
    /// <c>while (r.NextItem())</c>. A null where a number or a bool is expected reads as 0 or false.
    /// </summary>
    public sealed class JsonReader
    {
        const int MaxDepth = 64;

        readonly string text;
        readonly bool[] first = new bool[MaxDepth + 1];
        int at;
        int depth;
        string lastName;
        int valueAt = -1;

        public JsonReader(string text)
        {
            if (text == null) throw new ArgumentNullException("text");
            this.text = text;
        }

        /// <summary>Tests: hears the name of every property that is skipped, a field this client doesn't know.</summary>
        internal Action<string> SkippedProperty { get; set; }

        /// <summary>Reads one whole text with <paramref name="read"/>; text after the value is an error.</summary>
        public static T Parse<T>(string text, Func<JsonReader, T> read)
        {
            var reader = new JsonReader(text);
            T value = read(reader);
            reader.End();
            return value;
        }

        /// <summary>Only white space may follow.</summary>
        public void End()
        {
            SkipSpace();
            if (at != text.Length) throw Error("text after the end of the value");
        }

        public JsonKind Peek()
        {
            SkipSpace();
            if (at >= text.Length) throw Error("the text ends where a value should be");
            char c = text[at];
            switch (c)
            {
                case '{': return JsonKind.Object;
                case '[': return JsonKind.Array;
                case '"': return JsonKind.String;
                case 't':
                case 'f': return JsonKind.Bool;
                case 'n': return JsonKind.Null;
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) return JsonKind.Number;
                    throw Error("unexpected '" + c + "'");
            }
        }

        /// <summary>If the next value is null, reads it and returns true.</summary>
        public bool ReadNull()
        {
            if (Peek() != JsonKind.Null) return false;
            Word("null");
            return true;
        }

        public void BeginObject()
        {
            if (Peek() != JsonKind.Object) throw Error("an object was expected");
            at++;
            Push();
        }

        /// <summary>The name of the next property, or false at the end of the object.</summary>
        public bool NextProperty(out string name)
        {
            SkipSpace();
            if (at < text.Length && text[at] == '}')
            {
                at++;
                depth--;
                name = null;
                return false;
            }
            if (!first[depth]) Expect(',');
            first[depth] = false;
            if (Peek() != JsonKind.String) throw Error("a property name was expected");
            name = ReadStringToken();
            SkipSpace();
            Expect(':');
            SkipSpace();
            lastName = name;
            valueAt = at;
            return true;
        }

        public void BeginArray()
        {
            if (Peek() != JsonKind.Array) throw Error("an array was expected");
            at++;
            Push();
        }

        /// <summary>True if another item follows, false at the end of the array.</summary>
        public bool NextItem()
        {
            SkipSpace();
            if (at < text.Length && text[at] == ']')
            {
                at++;
                depth--;
                return false;
            }
            if (!first[depth]) Expect(',');
            first[depth] = false;
            return true;
        }

        /// <summary>A string, or null.</summary>
        public string ReadString()
        {
            if (ReadNull()) return null;
            if (Peek() != JsonKind.String) throw Error("a string was expected");
            return ReadStringToken();
        }

        public long ReadLong()
        {
            long? value = ReadNullableLong();
            return value ?? 0;
        }

        public long? ReadNullableLong()
        {
            if (ReadNull()) return null;
            string number = ReadNumberToken();
            long value;
            if (number.IndexOfAny(new[] { '.', 'e', 'E' }) >= 0
                || !long.TryParse(number, NumberStyles.AllowLeadingSign, CultureInfo.InvariantCulture, out value))
            {
                throw Error("a whole number was expected, not " + number);
            }
            return value;
        }

        public int ReadInt()
        {
            int? value = ReadNullableInt();
            return value ?? 0;
        }

        public int? ReadNullableInt()
        {
            long? value = ReadNullableLong();
            if (value == null) return null;
            if (value < int.MinValue || value > int.MaxValue) throw Error("the number " + value + " is too big");
            return (int)value.Value;
        }

        public double ReadDouble()
        {
            double? value = ReadNullableDouble();
            return value ?? 0;
        }

        public double? ReadNullableDouble()
        {
            if (ReadNull()) return null;
            string token = ReadNumberToken();
            double value;
            // .NET Framework and Mono throw for 1e400, newer .NET gives infinity: both are not a number of ours
            if (!double.TryParse(token, NumberStyles.Float, CultureInfo.InvariantCulture, out value) || double.IsInfinity(value))
            {
                throw Error("the number " + token + " is too large");
            }
            return value;
        }

        public bool ReadBool()
        {
            bool? value = ReadNullableBool();
            return value ?? false;
        }

        public bool? ReadNullableBool()
        {
            if (ReadNull()) return null;
            if (Peek() != JsonKind.Bool) throw Error("true or false was expected");
            if (text[at] == 't')
            {
                Word("true");
                return true;
            }
            Word("false");
            return false;
        }

        /// <summary>An ISO-8601 time such as 2026-12-25T10:00:00.123Z, as UTC; or null.</summary>
        public DateTime? ReadNullableDateTime()
        {
            string value = ReadString();
            if (value == null) return null;
            DateTime time;
            if (!JsonTime.TryParse(value, out time)) throw Error("a time was expected, not " + value);
            return time;
        }

        public DateTime ReadDateTime()
        {
            DateTime? value = ReadNullableDateTime();
            return value ?? default(DateTime);
        }

        /// <summary>A list, or null. <paramref name="read"/> reads one item.</summary>
        public List<T> ReadList<T>(Func<JsonReader, T> read)
        {
            if (ReadNull()) return null;
            var list = new List<T>();
            BeginArray();
            while (NextItem()) list.Add(read(this));
            return list;
        }

        /// <summary>An object of names and values, or null. <paramref name="read"/> reads one value.</summary>
        public Dictionary<string, T> ReadMap<T>(Func<JsonReader, T> read)
        {
            if (ReadNull()) return null;
            var map = new Dictionary<string, T>();
            BeginObject();
            string name;
            while (NextProperty(out name)) map[name] = read(this);
            return map;
        }

        /// <summary>Any value, as a tree.</summary>
        public JsonValue ReadValue()
        {
            return JsonValue.Read(this);
        }

        /// <summary>Reads over the next value, whatever it is.</summary>
        public void Skip()
        {
            if (SkippedProperty != null)
            {
                SkipSpace();
                if (at == valueAt) SkippedProperty(lastName);
            }
            SkipValue();
        }

        void SkipValue()
        {
            switch (Peek())
            {
                case JsonKind.Null: Word("null"); break;
                case JsonKind.Bool: ReadBool(); break;
                case JsonKind.Number: ReadNumberToken(); break;
                case JsonKind.String: ReadStringToken(); break;
                case JsonKind.Array:
                    BeginArray();
                    while (NextItem()) SkipValue();
                    break;
                case JsonKind.Object:
                    BeginObject();
                    string name;
                    while (NextProperty(out name)) SkipValue();
                    break;
            }
        }

        /// <summary>The text of the next number, checked by the grammar of RFC 8259.</summary>
        internal string ReadNumberToken()
        {
            if (Peek() != JsonKind.Number) throw Error("a number was expected");
            int start = at;
            if (text[at] == '-') at++;
            if (at < text.Length && text[at] == '0') at++;
            else if (!Digits()) throw Error("a broken number");
            if (at < text.Length && text[at] == '.')
            {
                at++;
                if (!Digits()) throw Error("a broken number");
            }
            if (at < text.Length && (text[at] == 'e' || text[at] == 'E'))
            {
                at++;
                if (at < text.Length && (text[at] == '+' || text[at] == '-')) at++;
                if (!Digits()) throw Error("a broken number");
            }
            return text.Substring(start, at - start);
        }

        internal string ReadStringToken()
        {
            at++; // the opening quote
            StringBuilder copy = null;
            int start = at;
            while (true)
            {
                if (at >= text.Length) throw Error("a string without its end");
                char c = text[at];
                if (c == '"')
                {
                    string value = copy == null ? text.Substring(start, at - start) : copy.Append(text, start, at - start).ToString();
                    at++;
                    return value;
                }
                if (c < ' ') throw Error("a control character in a string");
                if (c != '\\')
                {
                    at++;
                    continue;
                }
                if (copy == null) copy = new StringBuilder();
                copy.Append(text, start, at - start);
                at++;
                if (at >= text.Length) throw Error("a string without its end");
                char e = text[at++];
                switch (e)
                {
                    case '"': copy.Append('"'); break;
                    case '\\': copy.Append('\\'); break;
                    case '/': copy.Append('/'); break;
                    case 'b': copy.Append('\b'); break;
                    case 'f': copy.Append('\f'); break;
                    case 'n': copy.Append('\n'); break;
                    case 'r': copy.Append('\r'); break;
                    case 't': copy.Append('\t'); break;
                    case 'u':
                        if (at + 4 > text.Length) throw Error("a broken \\u escape");
                        int code;
                        if (!int.TryParse(text.Substring(at, 4), NumberStyles.AllowHexSpecifier, CultureInfo.InvariantCulture, out code))
                        {
                            throw Error("a broken \\u escape");
                        }
                        copy.Append((char)code);
                        at += 4;
                        break;
                    default: throw Error("an unknown escape \\" + e);
                }
                start = at;
            }
        }

        bool Digits()
        {
            int start = at;
            while (at < text.Length && text[at] >= '0' && text[at] <= '9') at++;
            return at > start;
        }

        void Word(string word)
        {
            if (string.CompareOrdinal(text, at, word, 0, word.Length) != 0) throw Error(word + " was expected");
            at += word.Length;
        }

        void Push()
        {
            if (depth == MaxDepth) throw Error("more than " + MaxDepth + " levels");
            depth++;
            first[depth] = true;
        }

        void Expect(char c)
        {
            SkipSpace();
            if (at >= text.Length || text[at] != c) throw Error("'" + c + "' was expected");
            at++;
        }

        void SkipSpace()
        {
            while (at < text.Length)
            {
                char c = text[at];
                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') return;
                at++;
            }
        }

        JsonException Error(string what)
        {
            return new JsonException("JSON: " + what + " at character " + at);
        }
    }

    /// <summary>Times in the JSON of the servers: ISO-8601 in UTC.</summary>
    public static class JsonTime
    {
        /// <summary>
        /// Reads 2026-12-25T10:00:00Z, with a fraction of up to 9 digits (Java writes nanoseconds; .NET keeps 7) or an offset.
        /// </summary>
        public static bool TryParse(string value, out DateTime time)
        {
            if (value == null)
            {
                time = default(DateTime);
                return false;
            }
            string trimmed = value;
            int dot = value.IndexOf('.');
            if (dot > 0)
            {
                int end = dot + 1;
                while (end < value.Length && value[end] >= '0' && value[end] <= '9') end++;
                if (end - dot - 1 > 7) trimmed = value.Substring(0, dot + 8) + value.Substring(end);
            }
            DateTimeOffset parsed;
            if (DateTimeOffset.TryParse(trimmed, CultureInfo.InvariantCulture,
                    DateTimeStyles.AssumeUniversal | DateTimeStyles.AllowWhiteSpaces, out parsed))
            {
                time = parsed.UtcDateTime;
                return true;
            }
            time = default(DateTime);
            return false;
        }

        /// <summary>2026-12-25T10:00:00.123Z: UTC, the fraction without its trailing zeros.</summary>
        public static string Format(DateTime time)
        {
            DateTime utc = time.Kind == DateTimeKind.Unspecified ? DateTime.SpecifyKind(time, DateTimeKind.Utc) : time.ToUniversalTime();
            return utc.ToString("yyyy'-'MM'-'dd'T'HH':'mm':'ss.FFFFFFF", CultureInfo.InvariantCulture) + "Z";
        }
    }
}
