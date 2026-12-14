using System.Collections;

namespace System.Runtime.Serialization;

/// <summary>Manages serialization processes at run time. This class cannot be inherited.</summary>
public sealed class SerializationObjectManager
{
	private readonly StreamingContext context;

	private readonly Hashtable seen = new Hashtable();

	private event SerializationCallbacks.CallbackHandler callbacks;

	/// <summary>Initializes a new instance of the <see cref="T:System.Runtime.Serialization.SerializationObjectManager" /> class. </summary>
	/// <param name="context">An instance of the <see cref="T:System.Runtime.Serialization.StreamingContext" /> class that contains information about the current serialization operation.</param>
	public SerializationObjectManager(StreamingContext context)
	{
		this.context = context;
	}

	/// <summary>Registers the object upon which events will be raised.</summary>
	/// <param name="obj">The object to register.</param>
	public void RegisterObject(object obj)
	{
		if (seen.Contains(obj))
		{
			return;
		}
		SerializationCallbacks sc = SerializationCallbacks.GetSerializationCallbacks(obj.GetType());
		seen[obj] = 1;
		sc.RaiseOnSerializing(obj, context);
		if (sc.HasSerializedCallbacks)
		{
			callbacks = (SerializationCallbacks.CallbackHandler)Delegate.Combine(callbacks, (SerializationCallbacks.CallbackHandler)((StreamingContext ctx) =>
			{
				sc.RaiseOnSerialized(obj, ctx);
			}));
		}
	}

	/// <summary>Invokes the OnSerializing callback event if the type of the object has one; and registers the object for raising the OnSerialized event if the type of the object has one.</summary>
	public void RaiseOnSerializedEvent()
	{
		if (callbacks != null)
		{
			callbacks(context);
		}
	}
}
