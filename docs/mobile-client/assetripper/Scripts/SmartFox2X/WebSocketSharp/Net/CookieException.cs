using System;
using System.Runtime.Serialization;

namespace WebSocketSharp.Net;

[Serializable]
public class CookieException : FormatException, ISerializable
{
	internal CookieException(string message)
		: base(message)
	{
	}

	internal CookieException(string message, Exception innerException)
		: base(message, innerException)
	{
	}

	protected CookieException(SerializationInfo serializationInfo, StreamingContext streamingContext)
		: base(serializationInfo, streamingContext)
	{
	}

	public CookieException()
	{
	}

	void ISerializable.GetObjectData(SerializationInfo serializationInfo, StreamingContext streamingContext)
	{
		base.GetObjectData(serializationInfo, streamingContext);
	}

	public override void GetObjectData(SerializationInfo serializationInfo, StreamingContext streamingContext)
	{
		base.GetObjectData(serializationInfo, streamingContext);
	}
}
