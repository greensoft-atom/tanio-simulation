#!/usr/bin/env python3
"""Makes the C# REST calls and types in client/Tanio.Client/Api/Generated from client/api/*.json
(docs/backend/csharp-client.md section 4.2), and ErrorCodes.cs from the Java sources and the docs.

    python3 client/tools/gen_api.py            write the files
    python3 client/tools/gen_api.py --check    fail if a file differs from what would be written

Python 3 without packages. Fails loudly on anything in the OpenAPI that it doesn't understand, instead of guessing.
"""
import glob
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
CLIENT = os.path.dirname(HERE)
ROOT = os.path.dirname(CLIENT)
SERVICES = ['identity', 'player', 'ranking', 'lobby']
OUT = os.path.join(CLIENT, 'Tanio.Client', 'Api', 'Generated')

# Calls that the library makes itself, or that change the tokens.
SKIP = {'Auth.refresh': 'TanioApi refreshes by itself, one refresh at a time (http-api.md rule 2)'}
# The calls that end the session: logout forgets the tokens also when the session is gone; deleting the account only when it
# worked (a refusal, a 401 too, must reach the player).
END_SESSION = {'Auth.logout': 'SendLogoutAsync', 'Auth.deleteAccount': 'SendDeleteAccountAsync'}
# Members of TanioApi that a group may not be named like.
RESERVED = {'Options', 'IsLoggedIn', 'AccountId', 'AccessToken', 'ForgetTokens', 'FreshAccessTokenAsync', 'RefreshAsync',
            'LoggedOut', 'UpdateNeeded', 'Maintenance', 'TokensChanged', 'Clock', 'RefreshRetryDelays', 'SendAsync'}
# Names of a generated call that a parameter may not have, and members of every class that a property may not have.
CALL_LOCALS = {'request', 'body', 'cancel', 'idempotencyKey', 'api', 'r', 'w'}
OBJECT_MEMBERS = {'Read', 'Write', 'ToString', 'Equals', 'GetHashCode', 'GetType', 'MemberwiseClone', 'Finalize'}
KEYWORDS = set('''abstract as base bool break byte case catch char checked class const continue decimal default delegate do
double else enum event explicit extern false finally fixed float for foreach goto if implicit in int interface internal is
lock long namespace new null object operator out override params private protected public readonly ref return sbyte sealed
short sizeof stackalloc static string struct switch this throw true try typeof uint ulong unchecked unsafe ushort using
virtual void volatile while'''.split())
HEADER = ('// Made by client/tools/gen_api.py from {source}. Don\'t change it here: change the Java code, write the OpenAPI\n'
          '// again (OpenApiTest, -Dtanio.openapi.write=true) and run env/client.sh gen (docs/backend/csharp-client.md 4.2).\n')


class Fail(Exception):
    pass


def pascal(name):
    if not re.match(r'^[A-Za-z][A-Za-z0-9_]*$', name):
        raise Fail('not a name for C#: ' + name)
    return name[0].upper() + name[1:]


def camel(name):
    name = re.sub(r'[^A-Za-z0-9]+(.)', lambda m: m.group(1).upper(), name)
    if not re.match(r'^[A-Za-z][A-Za-z0-9_]*$', name):
        raise Fail('not a name for C#: ' + name)
    name = name[0].lower() + name[1:]
    return '@' + name if name in KEYWORDS else name


def xml(text):
    return (text or '').replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('\n', ' ').strip()


def doc(indent, summary, remarks=None):
    lines = []
    if summary:
        lines.append(indent + '/// <summary>' + xml(summary) + '</summary>')
    if remarks:
        lines.append(indent + '/// <remarks>' + xml(remarks) + '</remarks>')
    return lines


class Type:
    """A C# type with the code that reads it (r = the JsonReader) and writes it (w = the JsonWriter, v = the value)."""

    def __init__(self, cs, value, read, write, enum=None):
        self.cs = cs          # the C# type
        self.value = value    # a value type (can be made nullable with ?)
        self.read = read      # template with {r}
        self.write = write    # template with {w} and {v}
        self.enum = enum      # the enum's name, if it is one


VALUE = {
    'long': ('ReadLong', 'ReadNullableLong', 'Long'),
    'int': ('ReadInt', 'ReadNullableInt', 'Long'),
    'double': ('ReadDouble', 'ReadNullableDouble', 'Double'),
    'bool': ('ReadBool', 'ReadNullableBool', 'Bool'),
    'DateTime': ('ReadDateTime', 'ReadNullableDateTime', 'DateTime'),
}


class Model:
    def __init__(self):
        self.enums = {}     # name -> values
        self.schemas = {}   # name -> (service, schema)
        self.groups = {}    # group -> (service, [(id, method, path, op)])

    def type_of(self, s, where):
        if '$ref' in s:
            name = s['$ref'].split('/')[-1]
            if name == 'JsonNode':
                return Type('JsonValue', False, '{r}.ReadValue()', '{w}.Value({v})')
            return Type(name, False, name + '.Read({r})', '{w}.Object({v})')
        for bad in ('allOf', 'oneOf', 'anyOf'):
            if bad in s:
                raise Fail(where + ': ' + bad + ' is not supported')
        if 'enum' in s:
            name = s.get('x-tanio-enum')
            if not name:
                raise Fail(where + ': an enum without x-tanio-enum')
            values = list(s['enum'])
            if self.enums.setdefault(name, values) != values:
                raise Fail('the enum ' + name + ' has two lists of values: ' + str(self.enums[name]) + ', ' + str(values))
            return Type(name, False, 'EnumText.Parse' + name + '({r}.ReadString())', '{w}.String(EnumText.Text({v}))', name)
        t = s.get('type')
        f = s.get('format')
        if t == 'integer':
            return self.value('int' if f == 'int32' else 'long')
        if t == 'number':
            return self.value('double')
        if t == 'boolean':
            return self.value('bool')
        if t == 'string':
            if f == 'date-time':
                return self.value('DateTime')
            return Type('string', False, '{r}.ReadString()', '{w}.String({v})')
        if t == 'array':
            item = self.element(s.get('items', {}), where + '[]')
            return Type('List<' + item.cs + '>', False,
                        '{r}.ReadList(rr => ' + braces(item.read.format(r='rr')) + ')',
                        '{w}.List({v}, (ww, vv) => ' + braces(item.write.format(w='ww', v='vv')) + ')')
        if t == 'object' or (t is None and not s.get('properties')):
            extra = s.get('additionalProperties')
            if isinstance(extra, dict) and extra:
                item = self.element(extra, where + '{}')
                return Type('Dictionary<string, ' + item.cs + '>', False,
                            '{r}.ReadMap(rr => ' + braces(item.read.format(r='rr')) + ')',
                            '{w}.Map({v}, (ww, vv) => ' + braces(item.write.format(w='ww', v='vv')) + ')')
            if s.get('properties'):
                raise Fail(where + ': an object without a name (give the Java class a name)')
            return Type('JsonValue', False, '{r}.ReadValue()', '{w}.Value({v})')
        raise Fail(where + ': the type ' + json.dumps(s) + ' is not supported')

    def value(self, cs):
        read, _, write = VALUE[cs]
        return Type(cs, True, '{r}.' + read + '()', '{w}.' + write + '({v})')

    def element(self, s, where):
        """The type of a list item or a map value: a value type that may be null becomes long? and so on, so that null stays
        null (an empty slot of a loadout is null, and 0 would be the item 0)."""
        item = self.type_of(s, where)
        if not (item.value and s.get('nullable', False)):
            return item
        write = '{{ if ({v}.HasValue) ' + item.write.format(w='{w}', v='{v}.Value') + '; else {w}.Null(); }}'
        return Type(item.cs + '?', False, nullable_read(item), write)


def braces(code):
    """Code that goes into a template again: its braces must stay braces."""
    return code.replace('{', '{{').replace('}', '}}')


def nullable_read(t):
    return '{r}.' + VALUE[t.cs][1] + '()'


# ---- the classes of the schemas ----

def schema_class(model, name, s, service):
    where = service + ':' + name
    if s.get('type') not in (None, 'object') or 'enum' in s:
        raise Fail(where + ': a schema that is not an object')
    for bad in ('allOf', 'oneOf', 'anyOf'):
        if bad in s:
            raise Fail(where + ': ' + bad + ' is not supported')
    props = s.get('properties', {})
    lines = doc('    ', s.get('description') or 'A JSON object of ' + service + '-service.')
    lines.append('    public sealed partial class ' + name + ' : IJsonObject')
    lines.append('    {')
    members = set()
    reads, writes = [], []
    for json_name in sorted(props):
        p = props[json_name]
        t = model.type_of(p, where + '.' + json_name)
        prop = pascal(json_name)
        if prop == name or prop in OBJECT_MEMBERS:
            prop += 'Value'
        if prop in members:
            raise Fail(where + ': two properties named ' + prop)
        members.add(prop)
        nullable = t.value and p.get('nullable', False)
        cs = t.cs + ('?' if nullable else '')
        text = [p.get('description', '')]
        limits = []
        if 'minLength' in p and p['minLength'] > 0 or 'maxLength' in p:
            limits.append('length ' + str(p.get('minLength', 0)) + ' to ' + str(p.get('maxLength', '…')))
        if 'pattern' in p:
            limits.append('pattern ' + p['pattern'])
        if 'example' in p:
            limits.append('example ' + json.dumps(p['example'], ensure_ascii=False))
        if limits:
            text.append('(' + '; '.join(limits) + ')')
        if t.enum:
            text.append('Unknown if the server sent a value this client doesn\'t know: see ' + prop + 'Raw.')
        lines += doc('        ', ' '.join(x for x in text if x) or None)
        init = ' = JsonValue.Null;' if t.cs == 'JsonValue' else ''
        lines.append('        public ' + cs + ' ' + prop + ' { get; set; }' + init)
        if t.enum:
            raw = prop + 'Raw'
            if raw in members or pascal(json_name + 'Raw') in [pascal(x) for x in props]:
                raise Fail(where + ': ' + raw + ' is taken')
            members.add(raw)
            lines += doc('        ', 'The text of ' + prop + ' as the server sent it.')
            lines.append('        public string ' + raw + ' { get; set; }')
            reads.append('case "%s": o.%s = r.ReadString(); o.%s = EnumText.Parse%s(o.%s); break;' % (json_name, raw, prop, t.enum, raw))
            writes.append('if (%s != 0 || %s != null) w.Name("%s").String(%s != 0 ? EnumText.Text(%s) : %s);'
                          % (prop, raw, json_name, prop, prop, raw))
            continue
        read = nullable_read(t) if nullable else t.read
        reads.append('case "%s": o.%s = %s; break;' % (json_name, prop, read.format(r='r')))
        if t.value and not nullable:
            writes.append(t.write.format(w='w.Name("%s")' % json_name, v=prop) + ';')
        elif t.value:
            writes.append('if (%s.HasValue) %s;' % (prop, t.write.format(w='w.Name("%s")' % json_name, v=prop + '.Value')))
        elif t.cs == 'JsonValue':
            writes.append('if (%s != null && !%s.IsNull) { w.Name("%s"); %s; }' % (prop, prop, json_name, t.write.format(w='w', v=prop)))
        else:
            writes.append('if (%s != null) { w.Name("%s"); %s; }' % (prop, json_name, t.write.format(w='w', v=prop)))
    lines.append('')
    lines += doc('        ', 'Reads one ' + name + ', or null.')
    lines.append('        public static ' + name + ' Read(JsonReader r)')
    lines.append('        {')
    lines.append('            if (r.ReadNull()) return null;')
    lines.append('            var o = new ' + name + '();')
    lines.append('            string name;')
    lines.append('            r.BeginObject();')
    lines.append('            while (r.NextProperty(out name))')
    lines.append('            {')
    lines.append('                switch (name)')
    lines.append('                {')
    for line in reads:
        lines.append('                    ' + line)
    lines.append('                    default: r.Skip(); break;')
    lines.append('                }')
    lines.append('            }')
    lines.append('            return o;')
    lines.append('        }')
    lines.append('')
    lines += doc('        ', 'Writes it as JSON; null values are left out.')
    lines.append('        public void Write(JsonWriter w)')
    lines.append('        {')
    lines.append('            w.BeginObject();')
    for line in writes:
        lines.append('            ' + line)
    lines.append('            w.EndObject();')
    lines.append('        }')
    lines.append('')
    lines.append('        public override string ToString()')
    lines.append('        {')
    lines.append('            var w = new JsonWriter();')
    lines.append('            Write(w);')
    lines.append('            return w.ToString();')
    lines.append('        }')
    lines.append('    }')
    return lines


# ---- the calls ----

def call_method(model, op_id, method, path, op, service):
    where = service + ':' + op_id
    group, java = op_id.split('.')
    name = pascal(java) + 'Async'
    auth = op.get('security') != []
    required, optional, body_lines = [], [], []
    path_code = '"' + path + '"'
    query_lines = []
    key = None
    for p in op.get('parameters', []):
        pin, pname = p['in'], p['name']
        t = model.type_of(p.get('schema', {}), where + ' ' + pname)
        if t.enum:
            raise Fail(where + ': an enum parameter is not supported')
        arg = camel(pname)
        if arg in CALL_LOCALS and pin != 'header':
            raise Fail(where + ': a parameter may not be named ' + arg + ' (a name of the generated code)')
        if pin == 'query' and t.cs not in ('string', 'long', 'int', 'bool'):
            raise Fail(where + ': a query parameter of the type ' + t.cs + ' is not supported (ApiRequest.Query)')
        if pin == 'path':
            required.append(t.cs + ' ' + arg)
            path_code = path_code.replace('{' + pname + '}', '" + ApiRequest.Part(' + arg + ') + "')
        elif pin == 'query':
            if p.get('required'):
                required.append(t.cs + ' ' + arg)
            else:
                optional.append(t.cs + ('?' if t.value else '') + ' ' + arg + ' = null')
            query_lines.append('request.Query("%s", %s);' % (pname, arg))
        elif pin == 'header' and pname == 'Idempotency-Key':
            key = 'idempotencyKey'
        else:
            raise Fail(where + ': the parameter ' + pin + ' ' + pname + ' is not supported')
    path_code = path_code.replace(' + ""', '')
    if '{' in path_code.replace('" + ApiRequest.Part(', ''):
        raise Fail(where + ': a part of the path has no parameter: ' + path)
    body = op.get('requestBody')
    if body:
        content = body.get('content', {})
        if list(content) != ['application/json']:
            raise Fail(where + ': a body that is not only JSON: ' + ', '.join(content))
        schema = content['application/json'].get('schema', {})
        t = model.type_of(schema, where + ' body')
        if t.cs == 'JsonValue' or t.value:
            raise Fail(where + ': a body that is not a class')
        required.append(t.cs + ' body')
        body_lines.append('if (body == null) throw new ArgumentNullException("body");')
        # the versions of the app are kept once, in TanioOptions: a body that leaves them out gets them from there
        props = model.schemas[t.cs][1].get('properties', {}) if t.cs in model.schemas else {}
        for json_name, empty, want in (('clientVersion', 'null', 'string'), ('gameDataVersion', '0', 'int')):
            if json_name not in props:
                continue
            p = props[json_name]
            pt = model.type_of(p, where + ' body.' + json_name)
            cs = pt.cs + ('?' if pt.value and p.get('nullable', False) else '')
            if cs != want:
                raise Fail(where + ': body.' + json_name + ' is ' + cs + ', the fill from TanioOptions needs ' + want)
            prop = pascal(json_name)
            body_lines.append('if (body.%s == %s) body.%s = api.Options.%s;' % (prop, empty, prop, prop))
        body_lines.append('request.Json(w => body.Write(w));')
    answer = None
    others = [c for c in op.get('responses', {}) if c not in ('200', '201', '204') and not c.startswith(('4', '5'))]
    if others:
        raise Fail(where + ': answers ' + ', '.join(others) + ' are not supported')
    for code in ('200', '201'):
        r = op.get('responses', {}).get(code)
        if r and r.get('content'):
            schema = next(iter(r['content'].values())).get('schema', {})
            answer = model.type_of(schema, where + ' answer')
            break
    returns = 'Task' if answer is None else 'Task<' + answer.cs + '>'
    if op_id in END_SESSION:
        if answer is not None:
            raise Fail(where + ': a call that ends the session has no answer')
        send = 'return api.%s(request, cancel);' % END_SESSION[op_id]
    elif answer is not None and answer.cs == 'LoginTokens':
        send = 'return api.SendLoginAsync(request, cancel);'
    elif answer is None:
        send = 'return api.SendAsync(request, cancel);'
    else:
        send = 'return api.SendAsync(request, r => %s, cancel);' % answer.read.format(r='r')
    args = required + (['string idempotencyKey'] if key else []) + optional + ['CancellationToken cancel = default(CancellationToken)']
    remark = method.upper() + ' ' + path + (' (no token)' if not auth else '') + (' (with an Idempotency-Key)' if key else '')
    lines = doc('        ', op.get('summary') or op.get('description'), remark)
    lines.append('        public %s %s(%s)' % (returns, name, ', '.join(args)))
    lines.append('        {')
    lines.append('            var request = new ApiRequest("%s", %s, %s);' % (method.upper(), path_code, 'true' if auth else 'false'))
    for line in query_lines + body_lines:
        lines.append('            ' + line)
    if key:
        lines.append('            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");')
        lines.append('            request.IdempotencyKey = idempotencyKey;')
    lines.append('            ' + send)
    lines.append('        }')
    return name, lines


def service_file(model, service, spec):
    lines = [HEADER.format(source='client/api/' + service + '.json'),
             'using System;', 'using System.Collections.Generic;', 'using System.Threading;', 'using System.Threading.Tasks;',
             'using Tanio.Client.Json;', '', 'namespace Tanio.Client.Api', '{']
    groups = {}
    for path in sorted(spec['paths']):
        for method in sorted(spec['paths'][path]):
            op = spec['paths'][path][method]
            op_id = op.get('operationId', '')
            if not re.match(r'^[A-Z][A-Za-z0-9]*\.[a-z][A-Za-z0-9]*$', op_id):
                raise Fail(service + ': the operation id "' + op_id + '" is not <Controller>.<method>')
            if op_id in SKIP:
                continue
            groups.setdefault(op_id.split('.')[0], []).append((op_id, method, path, op))
    api_lines, call_lines = [], []
    for group in sorted(groups):
        if group in RESERVED or group in model.groups:
            raise Fail(service + ': the group ' + group + ' is taken')
        model.groups[group] = service
        field = group[0].lower() + group[1:]
        api_lines += doc('        ', 'The calls of ' + group + 'Controller in ' + service + '-service.')
        api_lines.append('        public %sCalls %s { get { return %s ?? (%s = new %sCalls(this)); } }' % (group, group, field, field, group))
        api_lines.append('        %sCalls %s;' % (group, field))
        api_lines.append('')
        call_lines += doc('    ', 'The calls of ' + group + 'Controller in ' + service + '-service: api.' + group + '.')
        call_lines.append('    public sealed class %sCalls' % group)
        call_lines.append('    {')
        call_lines.append('        readonly TanioApi api;')
        call_lines.append('')
        call_lines.append('        internal %sCalls(TanioApi api)' % group)
        call_lines.append('        {')
        call_lines.append('            this.api = api;')
        call_lines.append('        }')
        names = set()
        for op_id, method, path, op in sorted(groups[group]):
            name, body = call_method(model, op_id, method, path, op, service)
            if name in names:
                raise Fail(service + ': two calls ' + group + '.' + name)
            names.add(name)
            call_lines.append('')
            call_lines += body
        call_lines.append('    }')
        call_lines.append('')
    lines.append('    public sealed partial class TanioApi')
    lines.append('    {')
    lines += api_lines[:-1]
    lines.append('    }')
    lines.append('')
    lines += call_lines
    for name in sorted(spec.get('components', {}).get('schemas', {})):
        owner, _ = model.schemas[name]
        if owner != service or name == 'JsonNode':
            continue
        lines += schema_class(model, name, spec['components']['schemas'][name], service)
        lines.append('')
    if lines[-1] == '':
        lines.pop()
    lines.append('}')
    return '\n'.join(lines) + '\n'


def enums_file(model):
    lines = [HEADER.format(source='client/api/*.json (x-tanio-enum)'), 'namespace Tanio.Client.Api', '{']
    for name in sorted(model.enums):
        values = model.enums[name]
        lines += doc('    ', 'The Java enum ' + name + '. Unknown: a value this client doesn\'t know (a newer server), or none.')
        lines.append('    public enum ' + name)
        lines.append('    {')
        lines.append('        Unknown = 0,')
        for v in values:
            if not re.match(r'^[A-Z][A-Z0-9_]*$', v):
                raise Fail('the enum value ' + v + ' of ' + name + ' is not a name')
            lines.append('        ' + v + ',')
        lines.append('    }')
        lines.append('')
    lines += doc('    ', 'The enums as the JSON text of the server, and back.')
    lines.append('    public static class EnumText')
    lines.append('    {')
    for name in sorted(model.enums):
        lines.append('        public static %s Parse%s(string text)' % (name, name))
        lines.append('        {')
        lines.append('            switch (text)')
        lines.append('            {')
        for v in model.enums[name]:
            lines.append('                case "%s": return %s.%s;' % (v, name, v))
            pass
        lines.append('                default: return %s.Unknown;' % name)
        lines.append('            }')
        lines.append('        }')
        lines.append('')
        lines.append('        public static string Text(%s value)' % name)
        lines.append('        {')
        lines.append('            switch (value)')
        lines.append('            {')
        for v in model.enums[name]:
            lines.append('                case %s.%s: return "%s";' % (name, v, v))
        lines.append('                default: return null;')
        lines.append('            }')
        lines.append('        }')
        lines.append('')
    lines.pop()
    lines.append('    }')
    lines.append('}')
    return '\n'.join(lines) + '\n'


# ---- the error codes ----

CODE = r'"([A-Z][A-Z0-9]*(?:_[A-Z0-9]+)*)"'
PATTERNS = [
    re.compile(r'HttpStatus\.([A-Z_]+),\s*' + CODE),          # new ApiException(HttpStatus.X, "CODE", ...), super(...), write(...)
    re.compile(r'\brefused\(\s*' + CODE),                     # refused("CODE", ...)
    re.compile(r'\.error\(\s*\w+,\s*\w+,\s*' + CODE),         # sockets.error(socket, rid, "CODE", ...)
    re.compile(r'\bcode\s*=\s*' + CODE),                      # code = "CODE"
]
DOC_ROW = re.compile(r'^\| `([A-Z][A-Z0-9_]+)` \| (\d{3})?')
STATUS = {'BAD_REQUEST': 400, 'UNAUTHORIZED': 401, 'FORBIDDEN': 403, 'NOT_FOUND': 404, 'CONFLICT': 409, 'GONE': 410,
          'PAYLOAD_TOO_LARGE': 413, 'UNPROCESSABLE_ENTITY': 422, 'UPGRADE_REQUIRED': 426, 'TOO_MANY_REQUESTS': 429,
          'INTERNAL_SERVER_ERROR': 500, 'BAD_GATEWAY': 502, 'SERVICE_UNAVAILABLE': 503}


CLIENT_CODES = [
    ('BAD_ANSWER', 'The answer was not the JSON that this client expected (a newer or broken server).'),
    ('LOBBY_TOO_FAST', 'More lobby requests in one second than LobbyConnection.MaxRequestsPerSecond: the lobby would close at 20 (4429).'),
]


def error_codes():
    codes = {}  # code -> {'status': set, 'where': set}
    for path in sorted(glob.glob(os.path.join(ROOT, 'backend', '*', 'src', 'main', 'java', '**', '*.java'), recursive=True)):
        service = os.path.relpath(path, os.path.join(ROOT, 'backend')).split(os.sep)[0]
        text = open(path, encoding='utf-8').read()
        for pattern in PATTERNS:
            for m in pattern.finditer(text):
                code = m.group(m.lastindex)
                entry = codes.setdefault(code, {'status': set(), 'where': set()})
                entry['where'].add(service)
                if m.lastindex == 2 and m.group(1) in STATUS:
                    entry['status'].add(STATUS[m.group(1)])
    documented = {}
    for name in ('http-api.md', 'lobby.md'):
        for line in open(os.path.join(ROOT, 'docs', 'backend', name), encoding='utf-8'):
            m = DOC_ROW.match(line)
            if m:
                documented[m.group(1)] = m.group(2)
    for code, status in documented.items():
        entry = codes.setdefault(code, {'status': set(), 'where': set()})
        entry['where'].add('docs')
        if status:
            entry['status'].add(int(status))
    for needed in ('AUTH_REQUIRED', 'AUTH_REFRESH_INVALID', 'CLIENT_TOO_OLD', 'MAINTENANCE'):
        if needed not in codes:
            raise Fail('the error code ' + needed + ' was not found')
    lines = [HEADER.format(source='the Java sources and docs/backend/http-api.md, lobby.md'), 'namespace Tanio.Client.Api', '{']
    lines += doc('    ', 'The codes of TanioApiException.Code, as the services send them (with the HTTP status where it is known). '
                 'The code is a string: a newer server may send one that isn\'t here.')
    lines.append('    public static class ErrorCodes')
    lines.append('    {')
    for code in sorted(codes):
        entry = codes[code]
        status = '/'.join(str(s) for s in sorted(entry['status']))
        where = ', '.join(sorted(entry['where']))
        lines.append('        /// <summary>%s(%s)</summary>' % (status + ' ' if status else '', where))
        lines.append('        public const string %s = "%s";' % (code, code))
    lines.append('')
    lines.append('        // The library\'s own codes (csharp-client.md 4.1). An answer without our JSON has the code HTTP_<status>.')
    lines.append('')
    for code, text in CLIENT_CODES:
        if code in codes:
            raise Fail('the client code ' + code + ' is a code of the server too')
        lines.append('        /// <summary>%s</summary>' % xml(text))
        lines.append('        public const string %s = "%s";' % (code, code))
    lines.append('')
    lines.append('        /// <summary>The code of an answer that isn\'t our JSON, as nginx\'s own 502 page: HTTP_502.</summary>')
    lines.append('        public static string Http(int status)')
    lines.append('        {')
    lines.append('            return "HTTP_" + status;')
    lines.append('        }')
    lines.append('    }')
    lines.append('}')
    return '\n'.join(lines) + '\n'


def build():
    model = Model()
    specs = {}
    for service in SERVICES:
        with open(os.path.join(CLIENT, 'api', service + '.json'), encoding='utf-8') as f:
            specs[service] = json.load(f)
        for name, s in specs[service].get('components', {}).get('schemas', {}).items():
            if name in model.schemas:
                other, before = model.schemas[name]
                if json.dumps(before, sort_keys=True) != json.dumps(s, sort_keys=True):
                    raise Fail('the schema ' + name + ' differs in ' + other + ' and ' + service)
                continue
            model.schemas[name] = (service, s)
    files = {}
    for service in SERVICES:
        files[pascal(service) + '.cs'] = service_file(model, service, specs[service])
    names = set(model.schemas) | set(model.enums) | {g + 'Calls' for g in model.groups}
    if len(names) != len(model.schemas) + len(model.enums) + len(model.groups):
        raise Fail('a schema, an enum and a group have the same name')
    files['Enums.cs'] = enums_file(model)
    files['ErrorCodes.cs'] = error_codes()
    return files


def main():
    check = '--check' in sys.argv[1:]
    try:
        files = build()
    except Fail as e:
        print('gen_api.py: ' + str(e), file=sys.stderr)
        return 1
    os.makedirs(OUT, exist_ok=True)
    stale = []
    present = {os.path.basename(p) for p in glob.glob(os.path.join(OUT, '*.cs'))}
    for name, text in sorted(files.items()):
        path = os.path.join(OUT, name)
        old = open(path, encoding='utf-8').read() if os.path.exists(path) else None
        if old != text:
            stale.append(name)
            if not check:
                with open(path, 'w', encoding='utf-8', newline='\n') as f:
                    f.write(text)
    extra = sorted(present - set(files))
    if check:
        if stale or extra:
            print('gen_api.py: the generated files are old (' + ', '.join(stale + extra) + '): run env/client.sh gen', file=sys.stderr)
            return 1
        return 0
    for name in extra:
        os.remove(os.path.join(OUT, name))
    print('gen_api.py: ' + (', '.join(stale) + ' written' if stale else 'nothing changed') + (', removed ' + ', '.join(extra) if extra else ''))
    return 0


if __name__ == '__main__':
    sys.exit(main())
