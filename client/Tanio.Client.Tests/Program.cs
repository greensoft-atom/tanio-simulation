using System;
using Tanio.Client.Api;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Threading.Tasks;

namespace Tanio.Client.Tests
{
    /// <summary>One test: a name and what it does.</summary>
    public sealed class TestCase
    {
        public string Name;
        public Func<Task> Run;
    }

    /// <summary>
    /// Runs every test of the library (docs/backend/csharp-client.md §8): env/client.sh test, or env/client.sh live for the tests
    /// against the running dev servers too. No test framework, so no packages. The exit code is the number of failed tests.
    /// </summary>
    public static class Program
    {
        static readonly TimeSpan Limit = TimeSpan.FromSeconds(90);

        public static int Main(string[] args)
        {
            TanioLog.Warn = m => Console.WriteLine("  warn: " + m);
            string live = null;
            string only = null;
            for (int i = 0; i < args.Length; i++)
            {
                if (args[i] == "--live" && i + 1 < args.Length) live = args[++i];
                else if (args[i] == "--only" && i + 1 < args.Length) only = args[++i];
            }
            var tests = new List<TestCase>();
            JsonTests.Add(tests);
            GeneratedTypesTests.Add(tests);
            ApiClientTests.Add(tests);
            ProtocolVectorTests.Add(tests);
            GameConnectionTests.Add(tests);
            LobbyConnectionTests.Add(tests);
            if (live != null) LiveRestTests.Add(tests, live);
            if (live != null) LiveGameTests.Add(tests, live);
            if (live != null) LiveLobbyTests.Add(tests, live);

            int failed = 0, passed = 0;
            var all = Stopwatch.StartNew();
            foreach (TestCase test in tests)
            {
                if (only != null && test.Name.IndexOf(only, StringComparison.OrdinalIgnoreCase) < 0) continue;
                var time = Stopwatch.StartNew();
                try
                {
                    Task run = test.Run();
                    if (!run.Wait(Limit)) throw new TimeoutException("more than " + Limit.TotalSeconds + " s");
                    passed++;
                    Console.WriteLine("ok    " + test.Name + " (" + time.ElapsedMilliseconds + " ms)");
                }
                catch (Exception e)
                {
                    failed++;
                    Exception cause = e is AggregateException && e.InnerException != null ? e.InnerException : e;
                    Console.WriteLine("FAIL  " + test.Name + ": " + cause);
                }
            }
            Console.WriteLine();
            Console.WriteLine(passed + " passed, " + failed + " failed, " + all.ElapsedMilliseconds + " ms");
            return failed;
        }

        /// <summary>The folder client/ of the repository, found from where the program runs.</summary>
        public static string ClientFolder()
        {
            string dir = AppContext.BaseDirectory;
            while (dir != null)
            {
                if (File.Exists(Path.Combine(dir, "api", "identity.json"))) return dir;
                if (File.Exists(Path.Combine(dir, "client", "api", "identity.json"))) return Path.Combine(dir, "client");
                dir = Path.GetDirectoryName(dir.TrimEnd(Path.DirectorySeparatorChar));
            }
            throw new InvalidOperationException("client/api not found above " + AppContext.BaseDirectory);
        }
    }

    /// <summary>The checks of the tests.</summary>
    public static class Check
    {
        public static void Equal<T>(T expected, T actual, string what)
        {
            if (!EqualityComparer<T>.Default.Equals(expected, actual))
            {
                throw new Exception(what + ": expected <" + expected + "> but was <" + actual + ">");
            }
        }

        public static void True(bool condition, string what)
        {
            if (!condition) throw new Exception(what);
        }

        public static TException Throws<TException>(Action action, string what) where TException : Exception
        {
            try
            {
                action();
            }
            catch (TException e)
            {
                return e;
            }
            catch (Exception e)
            {
                throw new Exception(what + ": expected " + typeof(TException).Name + " but got " + e.GetType().Name + ": " + e.Message);
            }
            throw new Exception(what + ": expected " + typeof(TException).Name + ", nothing was thrown");
        }

        public static async Task<TException> ThrowsAsync<TException>(Func<Task> action, string what) where TException : Exception
        {
            try
            {
                await action();
            }
            catch (TException e)
            {
                return e;
            }
            catch (Exception e)
            {
                throw new Exception(what + ": expected " + typeof(TException).Name + " but got " + e.GetType().Name + ": " + e.Message);
            }
            throw new Exception(what + ": expected " + typeof(TException).Name + ", nothing was thrown");
        }
    }
}
