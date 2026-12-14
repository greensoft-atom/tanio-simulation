using System;
using System.Collections.Generic;

namespace UnityEngine.Experimental.UIElements;

internal class Recycler
{
	public const int MaxInstancesPerType = 500;

	private Dictionary<Type, Stack<IRecyclable>> m_ReusableStacks = new Dictionary<Type, Stack<IRecyclable>>();

	public int Count
	{
		get
		{
			int num = 0;
			Dictionary<Type, Stack<IRecyclable>>.Enumerator enumerator = m_ReusableStacks.GetEnumerator();
			while (enumerator.MoveNext())
			{
				num += enumerator.Current.Value.Count;
			}
			return num;
		}
	}

	public void Trash(IRecyclable recyclable)
	{
		if (recyclable.isTrashed)
		{
			throw new ArgumentException("Trying to add an element to the Recycler more than once");
		}
		Type type = recyclable.GetType();
		if (!m_ReusableStacks.TryGetValue(type, out var value))
		{
			value = new Stack<IRecyclable>();
			m_ReusableStacks.Add(type, value);
		}
		recyclable.isTrashed = true;
		recyclable.OnTrash();
		if (value.Count < 500)
		{
			value.Push(recyclable);
		}
	}

	public void Clear()
	{
		m_ReusableStacks.Clear();
	}

	public TType TryReuse<TType>() where TType : IRecyclable
	{
		Type typeFromHandle = typeof(TType);
		TType result = default;
		if (m_ReusableStacks.TryGetValue(typeFromHandle, out var value) && value.Count > 0)
		{
			result = (TType)value.Pop();
			result.isTrashed = false;
			result.OnReuse();
		}
		return result;
	}
}
