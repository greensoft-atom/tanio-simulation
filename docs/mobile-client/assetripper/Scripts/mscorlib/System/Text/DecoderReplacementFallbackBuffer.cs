namespace System.Text;

/// <summary>Represents a substitute output string that is emitted when the original input byte sequence cannot be decoded. This class cannot be inherited.</summary>
/// <filterpriority>2</filterpriority>
public sealed class DecoderReplacementFallbackBuffer : DecoderFallbackBuffer
{
	private bool fallback_assigned;

	private int current;

	private string replacement;

	/// <summary>Gets the number of characters in the replacement fallback buffer that remain to be processed.</summary>
	/// <returns>The number of characters in the replacement fallback buffer that have not yet been processed.</returns>
	/// <filterpriority>1</filterpriority>
	public override int Remaining => fallback_assigned ? (replacement.Length - current) : 0;

	/// <summary>Initializes a new instance of the <see cref="T:System.Text.DecoderReplacementFallbackBuffer" /> class using the value of a <see cref="T:System.Text.DecoderReplacementFallback" /> object.</summary>
	/// <param name="fallback">A <see cref="T:System.Text.DecoderReplacementFallback" /> object that contains a replacement string. </param>
	public DecoderReplacementFallbackBuffer(DecoderReplacementFallback fallback)
	{
		if (fallback == null)
		{
			throw new ArgumentNullException("fallback");
		}
		replacement = fallback.DefaultString;
		current = 0;
	}

	/// <summary>Prepares the replacement fallback buffer to use the current replacement string.</summary>
	/// <returns>true if the replacement string is not empty; false if the replacement string is empty.</returns>
	/// <param name="bytesUnknown">An input byte sequence. This parameter is ignored unless an exception is thrown.</param>
	/// <param name="index">The index position of the byte in <paramref name="bytesUnknown" />. This parameter is ignored in this operation.</param>
	/// <exception cref="T:System.ArgumentException">This method is called again before the <see cref="M:System.Text.DecoderReplacementFallbackBuffer.GetNextChar" /> method has read all the characters in the replacement fallback buffer.  </exception>
	/// <filterpriority>1</filterpriority>
	public override bool Fallback(byte[] bytesUnknown, int index)
	{
		if (bytesUnknown == null)
		{
			throw new ArgumentNullException("bytesUnknown");
		}
		if (fallback_assigned && Remaining != 0)
		{
			throw new ArgumentException("Reentrant Fallback method invocation occured. It might be because either this FallbackBuffer is incorrectly shared by multiple threads, invoked inside Encoding recursively, or Reset invocation is forgotten.");
		}
		if (index < 0 || bytesUnknown.Length < index)
		{
			throw new ArgumentOutOfRangeException("index");
		}
		fallback_assigned = true;
		current = 0;
		return replacement.Length > 0;
	}

	/// <summary>Retrieves the next character in the replacement fallback buffer.</summary>
	/// <returns>The next character in the replacement fallback buffer.</returns>
	/// <filterpriority>2</filterpriority>
	public override char GetNextChar()
	{
		if (!fallback_assigned)
		{
			return '\0';
		}
		if (current >= replacement.Length)
		{
			return '\0';
		}
		return replacement[current++];
	}

	/// <summary>Causes the next call to <see cref="M:System.Text.DecoderReplacementFallbackBuffer.GetNextChar" /> to access the character position in the replacement fallback buffer prior to the current character position.</summary>
	/// <returns>true if the <see cref="M:System.Text.DecoderReplacementFallbackBuffer.MovePrevious" /> operation was successful; otherwise, false.</returns>
	/// <filterpriority>1</filterpriority>
	public override bool MovePrevious()
	{
		if (current == 0)
		{
			return false;
		}
		current--;
		return true;
	}

	/// <summary>Initializes all internal state information and data in the <see cref="T:System.Text.DecoderReplacementFallbackBuffer" /> object.</summary>
	/// <filterpriority>1</filterpriority>
	public override void Reset()
	{
		fallback_assigned = false;
		current = 0;
	}
}
