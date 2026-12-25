// Stubs of the few Unity 2019.4 types that client/unity uses, with Unity's names and signatures, so the dev server can compile
// those files (env/client.sh test). Nothing here runs: Unity has the real UnityEngine. Keep them to the real API
// (docs.unity3d.com/2019.4/Documentation/ScriptReference): a member that Unity 2019 doesn't have must not be added here.
using System;
using System.Collections.Generic;

namespace UnityEngine
{
    public class Object
    {
    }

    public class Component : Object
    {
    }

    public class Behaviour : Component
    {
    }

    public class MonoBehaviour : Behaviour
    {
    }

    public class YieldInstruction
    {
    }

    public class AsyncOperation : YieldInstruction
    {
        public bool isDone { get { throw new NotImplementedException(); } }
        public float progress { get { throw new NotImplementedException(); } }
        public event Action<AsyncOperation> completed { add { throw new NotImplementedException(); } remove { } }
    }

    public sealed class Debug
    {
        public static void Log(object message) { throw new NotImplementedException(); }
        public static void LogWarning(object message) { throw new NotImplementedException(); }
        public static void LogError(object message) { throw new NotImplementedException(); }
    }

    public sealed class Application
    {
        public static string version { get { throw new NotImplementedException(); } }
    }

    public sealed class Time
    {
        public static float time { get { throw new NotImplementedException(); } }
        public static float unscaledDeltaTime { get { throw new NotImplementedException(); } }
    }

    public sealed class Input
    {
        public static float GetAxis(string axisName) { throw new NotImplementedException(); }
        public static bool GetButton(string buttonName) { throw new NotImplementedException(); }
    }

    public class PlayerPrefs
    {
        public static string GetString(string key, string defaultValue) { throw new NotImplementedException(); }
        public static void SetString(string key, string value) { throw new NotImplementedException(); }
        public static bool HasKey(string key) { throw new NotImplementedException(); }
        public static void DeleteKey(string key) { throw new NotImplementedException(); }
        public static void Save() { throw new NotImplementedException(); }
    }
}

namespace UnityEngine.Networking
{
    public class DownloadHandler : IDisposable
    {
        public string text { get { throw new NotImplementedException(); } }
        public byte[] data { get { throw new NotImplementedException(); } }
        public void Dispose() { }
    }

    public sealed class DownloadHandlerBuffer : DownloadHandler
    {
    }

    public class UploadHandler : IDisposable
    {
        public string contentType { get { throw new NotImplementedException(); } set { } }
        public void Dispose() { }
    }

    public sealed class UploadHandlerRaw : UploadHandler
    {
        public UploadHandlerRaw(byte[] data) { }
    }

    public class UnityWebRequestAsyncOperation : AsyncOperation
    {
        public UnityWebRequest webRequest { get { throw new NotImplementedException(); } }
    }

    public class UnityWebRequest : IDisposable
    {
        public UnityWebRequest(string url, string method) { }
        public DownloadHandler downloadHandler { get { throw new NotImplementedException(); } set { } }
        public UploadHandler uploadHandler { get { throw new NotImplementedException(); } set { } }
        public int timeout { get { throw new NotImplementedException(); } set { } }
        public bool useHttpContinue { get { throw new NotImplementedException(); } set { } }
        public long responseCode { get { throw new NotImplementedException(); } }
        public bool isNetworkError { get { throw new NotImplementedException(); } }
        public bool isHttpError { get { throw new NotImplementedException(); } }
        public string error { get { throw new NotImplementedException(); } }
        public void SetRequestHeader(string name, string value) { }
        public UnityWebRequestAsyncOperation SendWebRequest() { throw new NotImplementedException(); }
        public Dictionary<string, string> GetResponseHeaders() { throw new NotImplementedException(); }
        public void Abort() { }
        public void Dispose() { }
    }
}
