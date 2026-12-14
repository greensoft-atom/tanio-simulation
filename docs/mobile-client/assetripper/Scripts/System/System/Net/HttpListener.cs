using System.Collections;
using System.Threading;

namespace System.Net;

/// <summary>Provides a simple, programmatically controlled HTTP protocol listener. This class cannot be inherited.</summary>
public sealed class HttpListener : IDisposable
{
	private AuthenticationSchemes auth_schemes;

	private HttpListenerPrefixCollection prefixes;

	private AuthenticationSchemeSelector auth_selector;

	private string realm;

	private bool ignore_write_exceptions;

	private bool unsafe_ntlm_auth;

	private bool listening;

	private bool disposed;

	private Hashtable registry;

	private ArrayList ctx_queue;

	private ArrayList wait_queue;

	/// <summary>Gets or sets the scheme used to authenticate clients.</summary>
	/// <returns>A bitwise combination of <see cref="T:System.Net.AuthenticationSchemes" /> enumeration values that indicates how clients are to be authenticated. The default value is <see cref="F:System.Net.AuthenticationSchemes.Anonymous" />.</returns>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	public AuthenticationSchemes AuthenticationSchemes
	{
		get
		{
			return auth_schemes;
		}
		set
		{
			CheckDisposed();
			auth_schemes = value;
		}
	}

	/// <summary>Gets or sets the delegate called to determine the protocol used to authenticate clients.</summary>
	/// <returns>An <see cref="T:System.Net.AuthenticationSchemeSelector" /> delegate that invokes the method used to select an authentication protocol. The default value is null.</returns>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	public AuthenticationSchemeSelector AuthenticationSchemeSelectorDelegate
	{
		get
		{
			return auth_selector;
		}
		set
		{
			CheckDisposed();
			auth_selector = value;
		}
	}

	/// <summary>Gets or sets a <see cref="T:System.Boolean" /> value that specifies whether your application receives exceptions that occur when an <see cref="T:System.Net.HttpListener" /> sends the response to the client.</summary>
	/// <returns>true if this <see cref="T:System.Net.HttpListener" /> should not return exceptions that occur when sending the response to the client; otherwise false. The default value is false.</returns>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	public bool IgnoreWriteExceptions
	{
		get
		{
			return ignore_write_exceptions;
		}
		set
		{
			CheckDisposed();
			ignore_write_exceptions = value;
		}
	}

	/// <summary>Gets a value that indicates whether <see cref="T:System.Net.HttpListener" /> has been started.</summary>
	/// <returns>true if the <see cref="T:System.Net.HttpListener" /> was started; otherwise, false.</returns>
	public bool IsListening => listening;

	/// <summary>Gets a value that indicates whether <see cref="T:System.Net.HttpListener" /> can be used with the current operating system.</summary>
	/// <returns>true if <see cref="T:System.Net.HttpListener" /> is supported; otherwise, false.</returns>
	public static bool IsSupported => true;

	/// <summary>Gets the Uniform Resource Identifier (URI) prefixes handled by this <see cref="T:System.Net.HttpListener" /> object.</summary>
	/// <returns>An <see cref="T:System.Net.HttpListenerPrefixCollection" /> that contains the URI prefixes that this <see cref="T:System.Net.HttpListener" /> object is configured to handle. </returns>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode, ControlEvidence" />
	/// </PermissionSet>
	public HttpListenerPrefixCollection Prefixes
	{
		get
		{
			CheckDisposed();
			return prefixes;
		}
	}

	/// <summary>Gets or sets the realm, or resource partition, associated with this <see cref="T:System.Net.HttpListener" /> object.</summary>
	/// <returns>A <see cref="T:System.String" /> value that contains the name of the realm associated with the <see cref="T:System.Net.HttpListener" /> object.</returns>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	public string Realm
	{
		get
		{
			return realm;
		}
		set
		{
			CheckDisposed();
			realm = value;
		}
	}

	/// <summary>Gets or sets a <see cref="T:System.Boolean" /> value that controls whether, when NTLM is used, additional requests using the same Transmission Control Protocol (TCP) connection are required to authenticate.</summary>
	/// <returns>true if the <see cref="T:System.Security.Principal.IIdentity" /> of the first request will be used for subsequent requests on the same connection; otherwise, false. The default value is false.</returns>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	[System.MonoTODO("Support for NTLM needs some loving.")]
	public bool UnsafeConnectionNtlmAuthentication
	{
		get
		{
			return unsafe_ntlm_auth;
		}
		set
		{
			CheckDisposed();
			unsafe_ntlm_auth = value;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Net.HttpListener" /> class.</summary>
	/// <exception cref="T:System.PlatformNotSupportedException">This class cannot be used on the current operating system. Windows Server 2003 or Windows XP SP2 is required to use instances of this class.</exception>
	public HttpListener()
	{
		prefixes = new HttpListenerPrefixCollection(this);
		registry = new Hashtable();
		ctx_queue = new ArrayList();
		wait_queue = new ArrayList();
		auth_schemes = AuthenticationSchemes.Anonymous;
	}

	/// <summary>Releases the resources held by this <see cref="T:System.Net.HttpListener" /> object.</summary>
	void IDisposable.Dispose()
	{
		if (!disposed)
		{
			Close(force: true);
			disposed = true;
		}
	}

	/// <summary>Shuts down the <see cref="T:System.Net.HttpListener" /> object immediately, discarding all currently queued requests.</summary>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode, ControlEvidence" />
	/// </PermissionSet>
	public void Abort()
	{
		if (!disposed && listening)
		{
			Close(force: true);
		}
	}

	/// <summary>Shuts down the <see cref="T:System.Net.HttpListener" /> after processing all currently queued requests.</summary>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode, ControlEvidence" />
	/// </PermissionSet>
	public void Close()
	{
		if (!disposed)
		{
			if (!listening)
			{
				disposed = true;
				return;
			}
			Close(force: false);
			disposed = true;
		}
	}

	private void Close(bool force)
	{
		CheckDisposed();
		System.Net.EndPointManager.RemoveListener(this);
		Cleanup(force);
	}

	private void Cleanup(bool close_existing)
	{
		lock (registry)
		{
			if (close_existing)
			{
				foreach (HttpListenerContext key in registry.Keys)
				{
					key.Connection.Close();
				}
				registry.Clear();
			}
			lock (ctx_queue)
			{
				foreach (HttpListenerContext item in ctx_queue)
				{
					item.Connection.Close();
				}
				ctx_queue.Clear();
			}
			lock (wait_queue)
			{
				foreach (System.Net.ListenerAsyncResult item2 in wait_queue)
				{
					item2.Complete("Listener was closed.");
				}
				wait_queue.Clear();
			}
		}
	}

	/// <summary>Begins asynchronously retrieving an incoming request.</summary>
	/// <returns>An <see cref="T:System.IAsyncResult" /> object that indicates the status of the asynchronous operation.</returns>
	/// <param name="callback">An <see cref="T:System.AsyncCallback" /> delegate that references the method to invoke when a client request is available.</param>
	/// <param name="state">A user-defined object that contains information about the operation. This object is passed to the <paramref name="callback" /> delegate when the operation completes.</param>
	/// <exception cref="T:System.Net.HttpListenerException">A Win32 function call failed. Check the exception's <see cref="P:System.Net.HttpListenerException.ErrorCode" /> property to determine the cause of the exception.</exception>
	/// <exception cref="T:System.InvalidOperationException">This object has not been started or is currently stopped.</exception>
	/// <exception cref="T:System.ObjectDisposedException">This object is closed.</exception>
	public IAsyncResult BeginGetContext(AsyncCallback callback, object state)
	{
		CheckDisposed();
		if (!listening)
		{
			throw new InvalidOperationException("Please, call Start before using this method.");
		}
		System.Net.ListenerAsyncResult listenerAsyncResult = new System.Net.ListenerAsyncResult(callback, state);
		lock (wait_queue)
		{
			lock (ctx_queue)
			{
				HttpListenerContext contextFromQueue = GetContextFromQueue();
				if (contextFromQueue != null)
				{
					listenerAsyncResult.Complete(contextFromQueue, synch: true);
					return listenerAsyncResult;
				}
			}
			wait_queue.Add(listenerAsyncResult);
			return listenerAsyncResult;
		}
	}

	/// <summary>Completes an asynchronous operation to retrieve an incoming client request.</summary>
	/// <returns>An <see cref="T:System.Net.HttpListenerContext" /> object that represents the client request.</returns>
	/// <param name="asyncResult">An <see cref="T:System.IAsyncResult" /> object that was obtained when the asynchronous operation was started.</param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="asyncResult" /> was not obtained by calling the <see cref="M:System.Net.HttpListener.BeginGetContext(System.AsyncCallback,System.Object)" /> method.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="asyncResult" /> is null.</exception>
	/// <exception cref="T:System.InvalidOperationException">The <see cref="M:System.Net.HttpListener.EndGetContext(System.IAsyncResult)" /> method was already called for the specified <paramref name="asyncResult" /> object.</exception>
	/// <exception cref="T:System.ObjectDisposedException">This object is closed.</exception>
	public HttpListenerContext EndGetContext(IAsyncResult asyncResult)
	{
		CheckDisposed();
		if (asyncResult == null)
		{
			throw new ArgumentNullException("asyncResult");
		}
		if (!(asyncResult is System.Net.ListenerAsyncResult listenerAsyncResult))
		{
			throw new ArgumentException("Wrong IAsyncResult.", "asyncResult");
		}
		if (!listenerAsyncResult.IsCompleted)
		{
			listenerAsyncResult.AsyncWaitHandle.WaitOne();
		}
		lock (wait_queue)
		{
			int num = wait_queue.IndexOf(listenerAsyncResult);
			if (num >= 0)
			{
				wait_queue.RemoveAt(num);
			}
		}
		HttpListenerContext context = listenerAsyncResult.GetContext();
		if (auth_schemes != AuthenticationSchemes.Anonymous)
		{
			context.ParseAuthentication(auth_schemes);
		}
		return context;
	}

	internal AuthenticationSchemes SelectAuthenticationScheme(HttpListenerContext context)
	{
		if (AuthenticationSchemeSelectorDelegate != null)
		{
			return AuthenticationSchemeSelectorDelegate(context.Request);
		}
		return auth_schemes;
	}

	/// <summary>Waits for an incoming request and returns when one is received.</summary>
	/// <returns>An <see cref="T:System.Net.HttpListenerContext" /> object that represents a client request.</returns>
	/// <exception cref="T:System.Net.HttpListenerException">A Win32 function call failed. Check the exception's <see cref="P:System.Net.HttpListenerException.ErrorCode" /> property to determine the cause of the exception.</exception>
	/// <exception cref="T:System.InvalidOperationException">This object has not been started or is currently stopped.-or-The <see cref="T:System.Net.HttpListener" /> does not have any Uniform Resource Identifier (URI) prefixes to respond to. See Remarks.</exception>
	/// <exception cref="T:System.ObjectDisposedException">This object is closed.</exception>
	public HttpListenerContext GetContext()
	{
		if (prefixes.Count == 0)
		{
			throw new InvalidOperationException("Please, call AddPrefix before using this method.");
		}
		IAsyncResult asyncResult = BeginGetContext(null, null);
		return EndGetContext(asyncResult);
	}

	/// <summary>Allows this instance to receive incoming requests.</summary>
	/// <exception cref="T:System.Net.HttpListenerException">A Win32 function call failed. Check the exception's <see cref="P:System.Net.HttpListenerException.ErrorCode" /> property to determine the cause of the exception.</exception>
	/// <exception cref="T:System.ObjectDisposedException">This object is closed.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode, ControlEvidence" />
	/// </PermissionSet>
	public void Start()
	{
		CheckDisposed();
		if (!listening)
		{
			System.Net.EndPointManager.AddListener(this);
			listening = true;
		}
	}

	/// <summary>Causes this instance to stop receiving incoming requests.</summary>
	/// <exception cref="T:System.ObjectDisposedException">This object has been closed.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode, ControlEvidence" />
	/// </PermissionSet>
	public void Stop()
	{
		CheckDisposed();
		listening = false;
		Close(force: false);
	}

	internal void CheckDisposed()
	{
		if (disposed)
		{
			throw new ObjectDisposedException(GetType().ToString());
		}
	}

	private HttpListenerContext GetContextFromQueue()
	{
		if (ctx_queue.Count == 0)
		{
			return null;
		}
		HttpListenerContext result = (HttpListenerContext)ctx_queue[0];
		ctx_queue.RemoveAt(0);
		return result;
	}

	internal void RegisterContext(HttpListenerContext context)
	{
		try
		{
			Monitor.Enter(registry);
			registry[context] = context;
			Monitor.Enter(wait_queue);
			Monitor.Enter(ctx_queue);
			if (wait_queue.Count == 0)
			{
				ctx_queue.Add(context);
				return;
			}
			System.Net.ListenerAsyncResult listenerAsyncResult = (System.Net.ListenerAsyncResult)wait_queue[0];
			wait_queue.RemoveAt(0);
			listenerAsyncResult.Complete(context);
		}
		finally
		{
			Monitor.Exit(ctx_queue);
			Monitor.Exit(wait_queue);
			Monitor.Exit(registry);
		}
	}

	internal void UnregisterContext(HttpListenerContext context)
	{
		try
		{
			Monitor.Enter(registry);
			Monitor.Enter(ctx_queue);
			int num = ctx_queue.IndexOf(context);
			if (num >= 0)
			{
				ctx_queue.RemoveAt(num);
			}
			registry.Remove(context);
		}
		finally
		{
			Monitor.Exit(ctx_queue);
			Monitor.Exit(registry);
		}
	}
}
