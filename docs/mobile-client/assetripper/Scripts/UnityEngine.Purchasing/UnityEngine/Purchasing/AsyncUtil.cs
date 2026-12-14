using System;
using System.Collections;

namespace UnityEngine.Purchasing;

[AddComponentMenu("")]
internal class AsyncUtil : MonoBehaviour, IAsyncUtil
{
	public void Get(string url, Action<string> responseHandler, Action<string> errorHandler)
	{
		WWW request = new WWW(url);
		StartCoroutine(Process(request, responseHandler, errorHandler));
	}

	public void Schedule(Action a, int delayInSeconds)
	{
		StartCoroutine(DoInvoke(a, delayInSeconds));
	}

	private IEnumerator DoInvoke(Action a, int delayInSeconds)
	{
		yield return new WaitForSeconds(delayInSeconds);
		a();
	}

	private IEnumerator Process(WWW request, Action<string> responseHandler, Action<string> errorHandler)
	{
		yield return request;
		if (request.error != null)
		{
			errorHandler(request.error);
		}
		else
		{
			responseHandler(request.text);
		}
	}
}
