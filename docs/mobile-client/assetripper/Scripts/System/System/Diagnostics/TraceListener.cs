using System.Collections;
using System.Collections.Specialized;
using System.Runtime.InteropServices;

namespace System.Diagnostics;

/// <summary>Provides the abstract base class for the listeners who monitor trace and debug output.</summary>
/// <filterpriority>2</filterpriority>
public abstract class TraceListener : MarshalByRefObject, IDisposable
{
	[ThreadStatic]
	private int indentLevel;

	[ThreadStatic]
	private int indentSize = 4;

	[ThreadStatic]
	private StringDictionary attributes = new StringDictionary();

	[ThreadStatic]
	private TraceFilter filter;

	[ThreadStatic]
	private TraceOptions options;

	private string name;

	private bool needIndent = true;

	/// <summary>Gets or sets the indent level.</summary>
	/// <returns>The indent level. The default is zero.</returns>
	/// <filterpriority>2</filterpriority>
	public int IndentLevel
	{
		get
		{
			return indentLevel;
		}
		set
		{
			indentLevel = value;
		}
	}

	/// <summary>Gets or sets the number of spaces in an indent.</summary>
	/// <returns>The number of spaces in an indent. The default is four spaces.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Set operation failed because the value is less than zero.</exception>
	/// <filterpriority>2</filterpriority>
	public int IndentSize
	{
		get
		{
			return indentSize;
		}
		set
		{
			indentSize = value;
		}
	}

	/// <summary>Gets or sets a name for this <see cref="T:System.Diagnostics.TraceListener" />.</summary>
	/// <returns>A name for this <see cref="T:System.Diagnostics.TraceListener" />. The default is an empty string ("").</returns>
	/// <filterpriority>2</filterpriority>
	public virtual string Name
	{
		get
		{
			return name;
		}
		set
		{
			name = value;
		}
	}

	/// <summary>Gets or sets a value indicating whether to indent the output.</summary>
	/// <returns>true if the output should be indented; otherwise, false.</returns>
	protected bool NeedIndent
	{
		get
		{
			return needIndent;
		}
		set
		{
			needIndent = value;
		}
	}

	/// <summary>Gets a value indicating whether the trace listener is thread safe. </summary>
	/// <returns>true if the trace listener is thread safe; otherwise, false. The default is false.</returns>
	[System.MonoLimitation("This property exists but is never considered.")]
	public virtual bool IsThreadSafe => false;

	/// <summary>Gets the custom trace listener attributes defined in the application configuration file.</summary>
	/// <returns>A <see cref="T:System.Collections.Specialized.StringDictionary" /> containing the custom attributes for the trace listener.</returns>
	/// <filterpriority>1</filterpriority>
	public StringDictionary Attributes => attributes;

	/// <summary>Gets and sets the trace filter for the trace listener.</summary>
	/// <returns>An object derived from the <see cref="T:System.Diagnostics.TraceFilter" /> base class.</returns>
	/// <filterpriority>2</filterpriority>
	[ComVisible(false)]
	public TraceFilter Filter
	{
		get
		{
			return filter;
		}
		set
		{
			filter = value;
		}
	}

	/// <summary>Gets or sets the trace output options.</summary>
	/// <returns>A bitwise combination of the enumeration values. The default is <see cref="F:System.Diagnostics.TraceOptions.None" />. </returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Set operation failed because the value is invalid.</exception>
	/// <filterpriority>2</filterpriority>
	[ComVisible(false)]
	public TraceOptions TraceOutputOptions
	{
		get
		{
			return options;
		}
		set
		{
			options = value;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Diagnostics.TraceListener" /> class.</summary>
	protected TraceListener()
		: this(string.Empty)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Diagnostics.TraceListener" /> class using the specified name as the listener.</summary>
	/// <param name="name">The name of the <see cref="T:System.Diagnostics.TraceListener" />. </param>
	protected TraceListener(string name)
	{
		Name = name;
	}

	/// <summary>When overridden in a derived class, closes the output stream so it no longer receives tracing or debugging output.</summary>
	/// <filterpriority>2</filterpriority>
	public virtual void Close()
	{
		Dispose();
	}

	/// <summary>Releases all resources used by the <see cref="T:System.Diagnostics.TraceListener" />.</summary>
	/// <filterpriority>2</filterpriority>
	public void Dispose()
	{
		Dispose(disposing: true);
		GC.SuppressFinalize(this);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Diagnostics.TraceListener" /> and optionally releases the managed resources.</summary>
	/// <param name="disposing">true to release both managed and unmanaged resources; false to release only unmanaged resources. </param>
	protected virtual void Dispose(bool disposing)
	{
	}

	/// <summary>Emits an error message to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class.</summary>
	/// <param name="message">A message to emit. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void Fail(string message)
	{
		Fail(message, string.Empty);
	}

	/// <summary>Emits an error message and a detailed error message to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class.</summary>
	/// <param name="message">A message to emit. </param>
	/// <param name="detailMessage">A detailed message to emit. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void Fail(string message, string detailMessage)
	{
		WriteLine("---- DEBUG ASSERTION FAILED ----");
		WriteLine("---- Assert Short Message ----");
		WriteLine(message);
		WriteLine("---- Assert Long Message ----");
		WriteLine(detailMessage);
		WriteLine(string.Empty);
	}

	/// <summary>When overridden in a derived class, flushes the output buffer.</summary>
	/// <filterpriority>2</filterpriority>
	public virtual void Flush()
	{
	}

	/// <summary>Writes the value of the object's <see cref="M:System.Object.ToString" /> method to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class.</summary>
	/// <param name="o">An <see cref="T:System.Object" /> whose fully qualified class name you want to write. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void Write(object o)
	{
		Write(o.ToString());
	}

	/// <summary>When overridden in a derived class, writes the specified message to the listener you create in the derived class.</summary>
	/// <param name="message">A message to write. </param>
	/// <filterpriority>2</filterpriority>
	public abstract void Write(string message);

	/// <summary>Writes a category name and the value of the object's <see cref="M:System.Object.ToString" /> method to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class.</summary>
	/// <param name="o">An <see cref="T:System.Object" /> whose fully qualified class name you want to write. </param>
	/// <param name="category">A category name used to organize the output. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void Write(object o, string category)
	{
		Write(o.ToString(), category);
	}

	/// <summary>Writes a category name and a message to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class.</summary>
	/// <param name="message">A message to write. </param>
	/// <param name="category">A category name used to organize the output. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void Write(string message, string category)
	{
		Write(category + ": " + message);
	}

	/// <summary>Writes the indent to the listener you create when you implement this class, and resets the <see cref="P:System.Diagnostics.TraceListener.NeedIndent" /> property to false.</summary>
	protected virtual void WriteIndent()
	{
		NeedIndent = false;
		string message = new string(' ', IndentLevel * IndentSize);
		Write(message);
	}

	/// <summary>Writes the value of the object's <see cref="M:System.Object.ToString" /> method to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class, followed by a line terminator.</summary>
	/// <param name="o">An <see cref="T:System.Object" /> whose fully qualified class name you want to write. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void WriteLine(object o)
	{
		WriteLine(o.ToString());
	}

	/// <summary>When overridden in a derived class, writes a message to the listener you create in the derived class, followed by a line terminator.</summary>
	/// <param name="message">A message to write. </param>
	/// <filterpriority>2</filterpriority>
	public abstract void WriteLine(string message);

	/// <summary>Writes a category name and the value of the object's <see cref="M:System.Object.ToString" /> method to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class, followed by a line terminator.</summary>
	/// <param name="o">An <see cref="T:System.Object" /> whose fully qualified class name you want to write. </param>
	/// <param name="category">A category name used to organize the output. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void WriteLine(object o, string category)
	{
		WriteLine(o.ToString(), category);
	}

	/// <summary>Writes a category name and a message to the listener you create when you implement the <see cref="T:System.Diagnostics.TraceListener" /> class, followed by a line terminator.</summary>
	/// <param name="message">A message to write. </param>
	/// <param name="category">A category name used to organize the output. </param>
	/// <filterpriority>2</filterpriority>
	public virtual void WriteLine(string message, string category)
	{
		WriteLine(category + ": " + message);
	}

	internal static string FormatArray(ICollection list, string joiner)
	{
		string[] array = new string[list.Count];
		int num = 0;
		foreach (object item in list)
		{
			array[num++] = ((item == null) ? string.Empty : item.ToString());
		}
		return string.Join(joiner, array);
	}

	/// <summary>Writes trace information, a data object and event information to the listener specific output.</summary>
	/// <param name="eventCache">A <see cref="T:System.Diagnostics.TraceEventCache" /> object that contains the current process ID, thread ID, and stack trace information.</param>
	/// <param name="source">A name used to identify the output, typically the name of the application that generated the trace event.</param>
	/// <param name="eventType">One of the <see cref="T:System.Diagnostics.TraceEventType" /> values specifying the type of event that has caused the trace.</param>
	/// <param name="id">A numeric identifier for the event.</param>
	/// <param name="data">The trace data to emit.</param>
	/// <filterpriority>1</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void TraceData(TraceEventCache eventCache, string source, TraceEventType eventType, int id, object data)
	{
		if (Filter != null && !Filter.ShouldTrace(eventCache, source, eventType, id, null, null, data, null))
		{
			return;
		}
		WriteLine($"{source} {eventType}: {id} : {data}");
		if (eventCache != null)
		{
			if ((TraceOutputOptions & TraceOptions.ProcessId) != TraceOptions.None)
			{
				WriteLine("    ProcessId=" + eventCache.ProcessId);
			}
			if ((TraceOutputOptions & TraceOptions.LogicalOperationStack) != TraceOptions.None)
			{
				WriteLine("    LogicalOperationStack=" + FormatArray(eventCache.LogicalOperationStack, ", "));
			}
			if ((TraceOutputOptions & TraceOptions.ThreadId) != TraceOptions.None)
			{
				WriteLine("    ThreadId=" + eventCache.ThreadId);
			}
			if ((TraceOutputOptions & TraceOptions.DateTime) != TraceOptions.None)
			{
				WriteLine("    DateTime=" + eventCache.DateTime.ToString("o"));
			}
			if ((TraceOutputOptions & TraceOptions.Timestamp) != TraceOptions.None)
			{
				WriteLine("    Timestamp=" + eventCache.Timestamp);
			}
			if ((TraceOutputOptions & TraceOptions.Callstack) != TraceOptions.None)
			{
				WriteLine("    Callstack=" + eventCache.Callstack);
			}
		}
	}

	/// <summary>Writes trace information, an array of data objects and event information to the listener specific output.</summary>
	/// <param name="eventCache">A <see cref="T:System.Diagnostics.TraceEventCache" /> object that contains the current process ID, thread ID, and stack trace information.</param>
	/// <param name="source">A name used to identify the output, typically the name of the application that generated the trace event.</param>
	/// <param name="eventType">One of the <see cref="T:System.Diagnostics.TraceEventType" /> values specifying the type of event that has caused the trace.</param>
	/// <param name="id">A numeric identifier for the event.</param>
	/// <param name="data">An array of objects to emit as data.</param>
	/// <filterpriority>1</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void TraceData(TraceEventCache eventCache, string source, TraceEventType eventType, int id, params object[] data)
	{
		if (Filter == null || Filter.ShouldTrace(eventCache, source, eventType, id, null, null, null, data))
		{
			TraceData(eventCache, source, eventType, id, FormatArray(data, " "));
		}
	}

	/// <summary>Writes trace and event information to the listener specific output.</summary>
	/// <param name="eventCache">A <see cref="T:System.Diagnostics.TraceEventCache" /> object that contains the current process ID, thread ID, and stack trace information.</param>
	/// <param name="source">A name used to identify the output, typically the name of the application that generated the trace event.</param>
	/// <param name="eventType">One of the <see cref="T:System.Diagnostics.TraceEventType" /> values specifying the type of event that has caused the trace.</param>
	/// <param name="id">A numeric identifier for the event.</param>
	/// <filterpriority>1</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void TraceEvent(TraceEventCache eventCache, string source, TraceEventType eventType, int id)
	{
		TraceEvent(eventCache, source, eventType, id, null);
	}

	/// <summary>Writes trace information, a message, and event information to the listener specific output.</summary>
	/// <param name="eventCache">A <see cref="T:System.Diagnostics.TraceEventCache" /> object that contains the current process ID, thread ID, and stack trace information.</param>
	/// <param name="source">A name used to identify the output, typically the name of the application that generated the trace event.</param>
	/// <param name="eventType">One of the <see cref="T:System.Diagnostics.TraceEventType" /> values specifying the type of event that has caused the trace.</param>
	/// <param name="id">A numeric identifier for the event.</param>
	/// <param name="message">A message to write.</param>
	/// <filterpriority>1</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void TraceEvent(TraceEventCache eventCache, string source, TraceEventType eventType, int id, string message)
	{
		TraceData(eventCache, source, eventType, id, message);
	}

	/// <summary>Writes trace information, a formatted array of objects and event information to the listener specific output.</summary>
	/// <param name="eventCache">A <see cref="T:System.Diagnostics.TraceEventCache" /> object that contains the current process ID, thread ID, and stack trace information.</param>
	/// <param name="source">A name used to identify the output, typically the name of the application that generated the trace event.</param>
	/// <param name="eventType">One of the <see cref="T:System.Diagnostics.TraceEventType" /> values specifying the type of event that has caused the trace.</param>
	/// <param name="id">A numeric identifier for the event.</param>
	/// <param name="format">A format string that contains zero or more format items, which correspond to objects in the <paramref name="args" /> array.</param>
	/// <param name="args">An object array containing zero or more objects to format.</param>
	/// <filterpriority>1</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.EnvironmentPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void TraceEvent(TraceEventCache eventCache, string source, TraceEventType eventType, int id, string format, params object[] args)
	{
		TraceEvent(eventCache, source, eventType, id, string.Format(format, args));
	}

	/// <summary>Writes trace information, a message, a related activity identity and event information to the listener specific output.</summary>
	/// <param name="eventCache">A <see cref="T:System.Diagnostics.TraceEventCache" /> object that contains the current process ID, thread ID, and stack trace information.</param>
	/// <param name="source">A name used to identify the output, typically the name of the application that generated the trace event.</param>
	/// <param name="id">A numeric identifier for the event.</param>
	/// <param name="message">A message to write.</param>
	/// <param name="relatedActivityId"> A <see cref="T:System.Guid" />  object identifying a related activity.</param>
	/// <filterpriority>1</filterpriority>
	[ComVisible(false)]
	public virtual void TraceTransfer(TraceEventCache eventCache, string source, int id, string message, Guid relatedActivityId)
	{
		TraceEvent(eventCache, source, TraceEventType.Transfer, id, $"{message}, relatedActivityId={relatedActivityId}");
	}

	/// <summary>Gets the custom attributes supported by the trace listener.</summary>
	/// <returns>A string array naming the custom attributes supported by the trace listener, or null if there are no custom attributes.</returns>
	protected internal virtual string[] GetSupportedAttributes()
	{
		return null;
	}
}
