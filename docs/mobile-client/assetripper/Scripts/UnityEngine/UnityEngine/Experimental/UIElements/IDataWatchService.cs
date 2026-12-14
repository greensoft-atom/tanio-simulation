using System;

namespace UnityEngine.Experimental.UIElements;

public interface IDataWatchService
{
	IDataWatchHandle AddWatch(VisualElement watcher, Object watched, Action OnDataChanged);
}
