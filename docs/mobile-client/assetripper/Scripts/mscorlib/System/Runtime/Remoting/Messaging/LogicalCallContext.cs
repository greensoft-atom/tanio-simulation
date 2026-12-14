using System.Collections;
using System.Runtime.InteropServices;
using System.Runtime.Serialization;

namespace System.Runtime.Remoting.Messaging;

/// <summary>Provides a set of properties that are carried with the execution code path during remote method calls.</summary>
[Serializable]
[ComVisible(true)]
public sealed class LogicalCallContext : ICloneable, ISerializable
{
	private Hashtable _data;

	private CallContextRemotingData _remotingData = new CallContextRemotingData();

	/// <summary>Gets a value indicating whether the current <see cref="T:System.Runtime.Remoting.Messaging.LogicalCallContext" /> contains information.</summary>
	/// <returns>A Boolean value indicating whether the current <see cref="T:System.Runtime.Remoting.Messaging.LogicalCallContext" /> contains information.</returns>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Infrastructure" />
	/// </PermissionSet>
	public bool HasInfo => _data != null && _data.Count > 0;

	internal Hashtable Datastore => _data;

	internal LogicalCallContext()
	{
	}

	internal LogicalCallContext(SerializationInfo info, StreamingContext context)
	{
		foreach (SerializationEntry item in info)
		{
			if (item.Name == "__RemotingData")
			{
				_remotingData = (CallContextRemotingData)item.Value;
			}
			else
			{
				SetData(item.Name, item.Value);
			}
		}
	}

	/// <summary>Empties a data slot with the specified name.</summary>
	/// <param name="name">The name of the data slot to empty. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Infrastructure" />
	/// </PermissionSet>
	public void FreeNamedDataSlot(string name)
	{
		if (_data != null)
		{
			_data.Remove(name);
		}
	}

	/// <summary>Retrieves an object associated with the specified name from the current instance.</summary>
	/// <returns>The object in the logical call context associated with the specified name.</returns>
	/// <param name="name">The name of the item in the call context. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Infrastructure" />
	/// </PermissionSet>
	public object GetData(string name)
	{
		if (_data != null)
		{
			return _data[name];
		}
		return null;
	}

	/// <summary>Populates a specified <see cref="T:System.Runtime.Serialization.SerializationInfo" /> with the data needed to serialize the current <see cref="T:System.Runtime.Remoting.Messaging.LogicalCallContext" />.</summary>
	/// <param name="info">The <see cref="T:System.Runtime.Serialization.SerializationInfo" /> to populate with data. </param>
	/// <param name="context">The contextual information about the source or destination of the serialization. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="info" /> is null. </exception>
	/// <exception cref="T:System.Security.SecurityException">The immediate caller does not have SerializationFormatter permission. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="SerializationFormatter, Infrastructure" />
	/// </PermissionSet>
	public void GetObjectData(SerializationInfo info, StreamingContext context)
	{
		info.AddValue("__RemotingData", _remotingData);
		if (_data == null)
		{
			return;
		}
		foreach (DictionaryEntry datum in _data)
		{
			info.AddValue((string)datum.Key, datum.Value);
		}
	}

	/// <summary>Stores the specified object in the current instance, and associates it with the specified name.</summary>
	/// <param name="name">The name with which to associate the new item in the call context. </param>
	/// <param name="data">The object to store in the call context. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Infrastructure" />
	/// </PermissionSet>
	public void SetData(string name, object data)
	{
		if (_data == null)
		{
			_data = new Hashtable();
		}
		_data[name] = data;
	}

	/// <summary>Creates a new object that is a copy of the current instance.</summary>
	/// <returns>A new object that is a copy of this instance.</returns>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Infrastructure" />
	/// </PermissionSet>
	public object Clone()
	{
		LogicalCallContext logicalCallContext = new LogicalCallContext();
		logicalCallContext._remotingData = (CallContextRemotingData)_remotingData.Clone();
		if (_data != null)
		{
			logicalCallContext._data = new Hashtable();
			foreach (DictionaryEntry datum in _data)
			{
				logicalCallContext._data[datum.Key] = datum.Value;
			}
		}
		return logicalCallContext;
	}
}
